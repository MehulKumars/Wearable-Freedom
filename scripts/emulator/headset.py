#!/usr/bin/env python3
"""A pretend Bluetooth headset for the Android emulator, made with Google's Bumble.

It calls itself a plain headset, as many cheap watches do, and writes down when the phone sends
it the sound of a call:

    headset.py NAME TRANSPORT LOG

The simulator picks its Bluetooth address, which is the first thing in the log. Send it SIGUSR1 to
answer a ringing call, as if somebody tapped the watch.
"""
import asyncio
import signal
import sys
import time

from bumble import hci, hfp, rfcomm
from bumble.core import PhysicalTransport
from bumble.device import Device, DeviceConfiguration
from bumble.keys import MemoryKeyStore
from bumble.pairing import PairingConfig, PairingDelegate
from bumble.transport import open_transport

HEADSET = 0x240404  # audio device, wearable headset
CONFIGURATION = hfp.HfConfiguration(
    supported_hf_features=[hfp.HfFeature.CLI_PRESENTATION_CAPABILITY],
    supported_hf_indicators=[],
    supported_audio_codecs=[hfp.AudioCodec.CVSD],
)


class Headset:
    def __init__(self, name, source, sink, log):
        self.log_file = open(log, 'a', buffering=1)
        self.phone = None
        self.device = Device.from_config_with_hci(
            DeviceConfiguration(
                name=name,
                class_of_device=HEADSET,
                classic_enabled=True,
                le_enabled=False,
            ),
            source,
            sink,
        )
        self.device.keystore = MemoryKeyStore()
        self.device.pairing_config_factory = lambda _: PairingConfig(
            mitm=False, delegate=PairingDelegate(PairingDelegate.NO_OUTPUT_NO_INPUT)
        )
        channel = rfcomm.Server(self.device).listen(self.on_channel)
        self.device.sdp_service_records = {
            0x00010001: hfp.make_hf_sdp_records(0x00010001, channel, CONFIGURATION)
        }
        self.device.on('connection', self.on_connection)
        self.device.on('sco_connection', self.on_sound)
        self.device.on('sco_connection_failure', lambda status: self.log(f'sound failed {status}'))

    def log(self, event):
        self.log_file.write(f'{time.time():.3f} {event}\n')

    async def start(self):
        await self.device.power_on()
        await self.device.set_discoverable(True)
        await self.device.set_connectable(True)
        self.log(f'ready {self.device.public_address.to_string(with_type_qualifier=False)}')

    def on_connection(self, connection):
        if connection.transport != PhysicalTransport.BR_EDR:
            return
        self.log('connected')
        connection.on('disconnection', lambda _: self.log('disconnected'))
        connection.on('sco_request', lambda link_type: self.on_sound_request(connection, link_type))

    def on_channel(self, channel):
        self.phone = hfp.HfProtocol(channel, CONFIGURATION)
        self.phone.on('ring', lambda: self.log('ring'))
        asyncio.create_task(self.phone.run())
        self.log('headset profile connected')

    def on_sound_request(self, connection, link_type):
        esco = link_type == hci.HCI_Connection_Complete_Event.LinkType.ESCO
        parameters = hfp.ESCO_PARAMETERS[
            hfp.DefaultCodecParameters.ESCO_CVSD_S4 if esco else hfp.DefaultCodecParameters.SCO_CVSD_D1
        ]
        command = hci.HCI_Enhanced_Accept_Synchronous_Connection_Request_Command(
            bd_addr=connection.peer_address, **parameters.asdict()
        )
        asyncio.create_task(self.device.send_async_command(command))

    def on_sound(self, link):
        self.log('sound on')
        link.on('disconnection', lambda _: self.log('sound off'))

    async def answer(self):
        self.log('answering')
        await self.phone.answer_incoming_call()


async def main(name, transport, log):
    async with await open_transport(transport) as (source, sink):
        headset = Headset(name, source, sink, log)
        asyncio.get_running_loop().add_signal_handler(
            signal.SIGUSR1, lambda: asyncio.create_task(headset.answer())
        )
        await headset.start()
        await source.terminated


if __name__ == '__main__':
    asyncio.run(main(*sys.argv[1:]))
