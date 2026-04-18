# ASCII Prototype: Top-Level Task Navigation

```text
+--------------------------------------------------+
| Android MOTTY                          [settings]|
+--------------------------------------------------+
| [ Monitor ]   [ Tunnel ]   [ Flash ]             |
| default tab     peer tab     peer tab            |
+--------------------------------------------------+
| Navigation shell only.                           |
| No global device/session strip lives here.       |
+--------------------------------------------------+
| Task-local content area                          |
|                                                  |
|  - monitor page                                  |
|  - tunnel page                                   |
|  - flash page                                    |
|                                                  |
+--------------------------------------------------+
| When SessionOwner != None:                       |
|  - current task tab remains active               |
|  - other task tabs are disabled                  |
|  - user must disconnect/cancel before switching  |
+--------------------------------------------------+
```
