# Started by name from outside the app's own process: by Shizuku, and by scripts/calls.sh.
-keep class io.github.mehulkumars.wearablefreedom.switcher.CallsSwitchService { <init>(...); }
-keep class io.github.mehulkumars.wearablefreedom.switcher.CallsSwitchCli { public static void main(java.lang.String[]); }

# Line numbers make reports of crashes useful, and hide nothing in an open project.
-keepattributes SourceFile,LineNumberTable
