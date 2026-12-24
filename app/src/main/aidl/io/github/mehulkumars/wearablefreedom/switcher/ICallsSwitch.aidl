package io.github.mehulkumars.wearablefreedom.switcher;

interface ICallsSwitch {
    // Shizuku calls this number when it stops the service.
    void destroy() = 16777114;

    // Positions of the calls switch, in the order of the addresses.
    boolean[] read(in String[] addresses) = 1;

    // Moves one switch and returns whether it ended up where it was asked to be.
    boolean set(String address, boolean on) = 2;

    // Connects or disconnects a device. True means that Android accepted the request.
    boolean connect(String address, boolean connect) = 3;
}
