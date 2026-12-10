# Logcat

The device's live log via `adb logcat`, right inside the app. Open the **Logcat** block from the panel
on the left. The log keeps recording while the block is hidden.

## Device and app

- **Device**: picked automatically when only one is connected. "Refresh" in its list re-reads devices.
- **Package**: the applicationId whose lines to show. Defaults to the selected project's package (from
  the flavor or the Firebase app). The arrow in the field lists running apps; while you type, only the
  matching ones stay. "(whole device)" clears the field and shows everything.
- Changing the device or package starts the log over from the start of the device buffer, so you also
  see what happened before you opened the block, such as a crash on startup.

## App restarts

Logcat isn't pinned to one pid. When the app crashes or restarts, it gets a new pid; the block notices
through ActivityManager's records and shows "PROCESS STARTED" and "PROCESS ENDED" separator rows. The
app's extra processes (`com.app:sync` and the like) are included too. Separators show with any filter.

## Filter

A filter is a list of terms separated by spaces. A row shows when all terms hold. Case doesn't matter.

- `word`: in the tag or the message.
- `tag:Network`: the tag contains "Network".
- `msg:timeout` or `message:timeout`: the message contains "timeout".
- `level:W`: this level or higher. Order: `V` < `D` < `I` < `W` < `E` < `F`.
- `pid:1234`, `tid:1234`: that exact process or thread.
- `line:text`: searches the whole row (time, pid, tid, level, tag and message together).
- `-term`: negation, rows matching the term are hidden. For example `-tag:chatty`.

Several terms with the **same** key mean "or"; different keys mean "and":

```
tag:Network tag:Okhttp level:W
```

This shows warnings and errors tagged Network **or** Okhttp.

## Regular expressions

Put `~` before the colon and the value becomes a regular expression (Java/Kotlin syntax):

- `tag~:^(Net|Http)`: the tag starts with Net or Http.
- `msg~:user=\d+`: the message has `user=` and a number.
- `line~:\bE .*Exception`: a level E row that mentions Exception further on.
- `~:regex` without a key: a regular expression on the tag or the message.
- `-msg~:^Choreographer`: negation works for regular expressions too.

An unfinished or broken expression is searched as plain text, so the log doesn't vanish mid-typing.

## Spaces and quotes

Put values with spaces in double quotes: `msg:"connection reset"` or `line~:"E Auth.*token expired"`.
To include a quote itself, write `\"`.

## Filter history

A filter goes into the history when you press Enter or leave it unchanged for 2 seconds. The arrow in
the field opens the last 20 filters, with "Clear history" at the bottom. History is kept between runs.

## Columns and buttons

- **Columns** in the block's toolbar switch time, PID-TID, tag and level on and off. The message is
  always shown, and without the level column the text color still tells the level. The choice is saved.
- **Pause** freezes the list. New rows aren't lost and appear after "Resume".
- **Restart** starts the log over, for example after the device was reconnected.
- **Copy** takes the visible rows with the same columns as on screen.
- **Clear** clears only the screen. The device buffer stays, and after a restart the old rows return.
- The last 50,000 rows are kept; the oldest are dropped.
