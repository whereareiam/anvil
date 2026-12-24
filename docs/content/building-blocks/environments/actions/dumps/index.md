---
title: Dumping threads and memory
description: See what a server or proxy that hangs waits for, and what fills its memory.
---

Dump a process when a test needs to know what its JVM is doing: which lock a server that stopped answering
waits for, or which objects a plugin keeps alive. `processes.dump(name, kind)` writes the dump to a file in the
process's workspace, returns the file's path there and lets the process run on.

```java
import me.whereareiam.anvil.api.process.ScenarioProcesses.DumpKind;
```

```java
var processes = anvil.processes();
String file = processes.dump("lobby", DumpKind.THREADS);
String threads = processes.server("lobby").files().read(file);
```

| Kind | What it holds | File |
|---|---|---|
| `THREADS` | What each thread is doing, and the locks it holds or waits for | `threads-<time>.txt` |
| `HEAP` | Every live object | `heap-<time>.hprof` |

An `[Anvil]` line in the console names each file. Open a heap dump with a tool such as Eclipse MAT or VisualVM.

## Dumps Anvil takes itself

When a server or proxy does not become ready or does not stop in time, Anvil prints its threads to
`anvil-console.log` before it ends the process, below one of these lines:

```text
[Anvil] Process 'lobby' did not become ready in time; its threads:
[Anvil] Process 'lobby' did not stop in time; its threads:
```

Anvil never dumps a heap by itself.

## Keep a heap dump

The workspace of a scenario that succeeds is deleted with the dumps in it. Copy a dump you want to look at later
while the scenario is open:

```java
String file = processes.dump("lobby", DumpKind.HEAP);
Files.write(Path.of("build", file), processes.server("lobby").files().readBytes(file));
```

A failed scenario keeps its workspace unless `keepFailedWorkspaces` is off.

## Limits

- The process stands still while its heap is written, and the file can grow as large as the memory it uses.
- The dump is taken with `jcmd`, which a JDK brings and a JRE does not. With Docker execution, map an image with a
  JDK, such as `eclipse-temurin:21-jdk`.
- Only a running server or proxy is dumped. A frozen process has to be [thawed](../freezes/index.md) first, and a
  container has no JVM that Anvil knows of.
- A dump that Anvil takes itself and that fails is attached to the timeout as a suppressed exception. A dump your
  test asks for throws, and marks the scenario unsuccessful when the JVM did not make it.
