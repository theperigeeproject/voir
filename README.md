# Voir

A portable, peer-to-peer remote desktop, working out-of-the-box no questions.

No resolution scaling issues. 
No protocol negotiation issues. 
No handshake format issues.
No how do I wire the driver issues.
No outdated binary for Mac issues. 
No freezing input because a gif was too large issues.
No making desktop streaming the only thing that slow machine does issue. 
No you have to allow it on the router issues.
No unreadable text or uncompressed photos issues.
No can't watch, I don't have a desktop environment issues.

Possibly more. 
---

## Quick start

Requirements: **Java 17+**. 
(terminal viewer additionally needs [chafa](https://hpjansson.org/chafa/) on `PATH`).

Same artifact for all scenarios. 
Build: 

```bash
mvn clean package
```

Starting up a server exposing it's desktop:

```bash
java -jar target/voir-1.3.4.jar -sender -server -port 5069
```

On the client that watches and controls it:

```bash
java -jar target/voir-1.3.4.jar -viewer -client
```

The `-sender`/`-viewer` pair says *who shares* and *who watches*; the
`-server`/`-client` pair says *who listens* and *who dials*. The two are
independent — see [Roles and transport](#roles-and-transport).

---

## Roles and transport

Voir separates two things that are easy to conflate:

| Axis | Values | Meaning |
|---|---|---|
| **Functional role** | `-sender`, `-viewer` | who shares the screen vs who watches/controls |
| **Transport role** | `-server`, `-client` | who listens vs who dials out |

Any of the four combinations is legal:

```bash
-sender -server    # share, and wait for a viewer to connect
-sender -client    # share, and dial out to a viewer that is listening
-viewer -client    # watch, and dial a sender
-viewer -server    # watch, and wait for a sender to dial in
```

This makes reverse/NAT setups (`-sender -client` dialling out from behind a
firewall) fall out for free, without any separate tunnelling feature.

---

## Command-line reference

```
java -jar voir.jar <-sender|-viewer> <-server|-client> [options]
```

| Flag | Applies to | Default | Meaning |
|---|---|---|---|
| `-host HOST` | client | `localhost` | host to dial (ignored by a server) |
| `-port PORT` | both | `5069` | listen port (server) / dial port (client) |
| `-threads N` | sender | CPU cores | worker threads for tile compare/compress |
| `-superkey T` | sender | `AUTO` | super-key mapping: `WIN`, `MAC`, or `AUTO` |
| `-peerTimeout MS` | both | `20000` | ms of peer silence before dropping the connection |
| `-readonly` | both | off | sender: ignore all remote input · viewer: watch without forwarding input |
| `-terminal` | viewer | off | render in the terminal (chafa) instead of a Swing window; read-only |
| `-chafaFormat F` | viewer `-terminal` | `symbols` | chafa `--format`: `symbols`, `sixel`, `kitty`, `iterm`, … |

There is deliberately **no config file**. Running the jar with no arguments
prints usage.

---

## Frontends

**Swing viewer** — the default graphical frontend. Shows the remote screen,
forwards mouse and keyboard, with a status bar (FPS, resolution, cursor, tile
size) and a menu for streaming control and diagnostics. Add `-readonly` to
watch without ever forwarding input.

**Terminal viewer** (`-terminal`) — a read-only frontend that renders the
remote screen into your terminal using chafa. Same wire protocol, same liveness
machinery as the Swing viewer; only the output differs. It never forwards
keystrokes or mouse events, so it is safe for watching a screen you must not
touch.

The default chafa format is `symbols` (ANSI/Unicode blocks, works in almost any
terminal). Sixel is never guessed — it must be requested explicitly with
`-chafaFormat sixel` (or the `VOIR_CHAFA_FORMAT` environment variable), because
an earlier auto-detection shipped a black screen on terminals that looked
sixel-capable but silently ignored the sequences.

---

## Image encoding

Screen content is heterogeneous, so Voir tiles the frame and lets you choose
how each changed tile is encoded. The modes are selected per session from the
viewer's menu:

| Mode | What it does | Optimises |
|---|---|---|
| `JPG` | one lossy encode | smallest tiles, cheapest |
| `PNG` | one lossless encode | fidelity |
| `MIXED_SIZE` | encode both, send the smaller | bytes on the wire |
| `MIXED_TIME` | encode both in parallel, send the first done | tile latency |

`MIXED_SIZE` compares byte counts only, so a lossy JPEG can win over a slightly
larger lossless PNG — that is the bargain it strikes. `MIXED_TIME` cannot
actually cancel the losing encode (ImageIO has no interrupt hook), so it buys
predictable latency rather than saved CPU.

---

## Security

Voir is **peer-to-peer only** and ships with **no authentication, no
encryption, and no abuse detection**. That is a deliberate consequence of
being out-of-the-box and environment-agnostic, but it means the tool is **not
meant to face the internet directly**. Run it on a network you trust, over a
tunnel, or both. Anyone who can reach the listening port can watch and control
the host.

---

## Building from source

```bash
mvn -B clean package      # -> target/voir-1.3.4.jar (shaded, runnable)
mvn -B test               # run the test suite
```

The project also ships small helpers (`build.sh`, `test.sh`, `run.sh`) that tee
their output to a log. `run.sh` just forwards arguments to the jar.

---

## Project layout

```
src/main/java/pl/perigee/voir/
  Main.java            entry point: dispatches role × transport
  LoopRunner.java      abstract tick loop; error accounting
  LivenessWatch.java   shared "peer went silent" check
  protocol/            wire format, frame framing, command objects
  transport/           server/client sockets behind a TransportSource
  sender/              screen capture, tile/compare/compress, input executor
  viewer/              Swing viewer, decoding, input forwarding
  viewer/terminal/     read-only chafa frontend
```

## Changelog

### 1.3.4

- Added an "indicate updated regions" debug overlay (View → Indicate updated
  regions): the tiles changed in the latest frame flash red, so screen activity
  is visible at a glance.

### 1.3.3

- The sender's connection loop interval is now adjustable (`SETSEND`), instead
  of being a hardcoded 50 ms — the previous value capped the frame rate.
- Graph rendering fixes (frame stroke width, proportional sizing).

### 1.3.2

- Reworked the GUI viewer status bar into two stacked bars: sender settings and
  live performance metrics (FPS, updated tiles, traffic per frame / second /
  tile, tile update time).
- Added traffic counters (bytes per frame summed on the viewer side).
- Added an on-canvas stats HUD (View → Stats): live metric text plus a line-graph
  history drawn over the frame.

## Documentation

Significant decisions are recorded as structured text files under
[`docs/adr/`](docs/adr/) — architectural (ADR), technical (TDD),
infrastructure (IDR), functional (FR), non-functional (NFR), and product (PRD)
records, each numbered per type.
