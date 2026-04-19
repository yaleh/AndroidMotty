# ASCII Prototype: Serial Target Config Component

```text
+------------------------------------------+
| Serial Target                     [r]    |
+------------------------------------------+
| [ USB Serial v ]      [ 2000000 ]        |
+------------------------------------------+
|                                          |
+------------------------------------------+
```

Locked-state variant:

```text
+------------------------------------------+
| Serial Target                     [r]    |
+------------------------------------------+
| [ USB Serial v ]      [ 2000000 ]        |
+------------------------------------------+
| Locked by active session                 |
+------------------------------------------+
```

Error-state variant:

```text
+------------------------------------------+
| Serial Target                     [r]    |
+------------------------------------------+
| [ USB Serial v ]      [ 2000000 ]        |
+------------------------------------------+
| State: permission denied                 |
+------------------------------------------+
```

Interpretation notes:

- this component shows task-local device and serial settings only
- it does not provide `connect`, `disconnect`, `retry`, or `cancel`
- those actions remain owned by the enclosing task page
- normal-state permission, ownership, and USB-ready facts are not shown as standalone rows
- device and baud share one compact row
- the state row keeps a fixed height even when empty, so lock/error text does not shift the surrounding layout
- state text is reserved for lock, warning, and error conditions
- when a session becomes active, the component keeps the same primary layout and switches device/baud controls into non-editable state instead of replacing the layout
