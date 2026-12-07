# Rail exchanges: every reachable gate on one graph

> **Superseded 2026-11-19.** The owner rejected the exchange for the limits it put on players (grouping by access,
> 16 spokes, one train inside at a time). Trains now route through gates by railheads linked on demand - see the
> "Trains route through gates by railheads linked on demand" entry in `AGENTS.md`. Phase A (`TrackGraphMixin`) was
> kept; the exchange code (`ExchangeKey`, `ExchangeLayout`, `JunctionWorks`, `RailCommands`) was deleted. Kept as
> the record of what was tried, including Phase B's proof that curved track laid by code works in the corridor.

Written 2026-11-12 as a brief for an implementing agent. A reviewer will check the result against this document,
so keep the **Status** section at the bottom up to date as you go.

Read `AGENTS.md` first (the rail invariants, the test rules, the public-repo rules), then
`docs/rail-gates-plan.md` (how rail gates work today). Do not commit; the owner commits.

## The problem

A rail lane today is three pieces: the player's track into a gate, a corridor in `aerowarptics:rift_corridor`, and
a stub laid out of **the one gate the near gate is routed to**. Two things break schedules:

1. **Stations fall off the graph when a lane is joined.** Create's `TrackGraph.removeNode` strips the edge points
   (stations, signals, observers) off the nodes next to a join and calls `point.invalidate(level)` so each block
   entity rebuilds its point. `invalidate` looks the block entity up in the level it was handed, not the point's
   own dimension. A lane's graph spans two dimensions, so half the points are never told. `RailPoints` repairs
   this afterwards by sweeping, which leaves a window, misses unloaded chunks, and only knows about our own joins.
2. **Stations beyond a gate that is not the current route are on another graph.** A plain Dial re-routes a gate's
   lanes, taking the far end up and laying it elsewhere. A schedule naming a station past the old far gate then
   reads "No station on graph matches".

## The design

**Phase A** fixes (1) at the source with a mixin. **Phases B onward** fix (2) by replacing "one far end per lane"
with an **exchange**: a junction in the corridor dimension that every rail gate in the same access group runs
into. All those gates' tracks are then permanently one Create graph, Create's own pathfinding picks the way
through, and the gates open on demand for each train.

```
 gate A track ══ portal ══ spoke A ══════╗   (curves)
 gate B track ══ portal ══ spoke B ══════╬══ bus (runs along Z)
 gate C track ══ portal ══ spoke C ══════╝
        real worlds      |        rift_corridor dimension
```

- A **spoke** is what a lane's corridor becomes: straight track along +X from the west mouth, as now. Its west
  track is bound to the player's track at the gate, as now. Its east end is **not** a portal any more: it ends in
  two curves, one turning north and one turning south onto the bus.
- The **bus** is a straight line along Z, east of the spoke ends. A train leaving spoke A turns onto the bus,
  runs along it, and turns west into spoke B.
- **A gate's own track is its way out.** Nothing is laid at a far gate any more: no stub, no apron, no socket in a
  far cell. A gate nobody has run track into is not on the rail network.
- **Removing a gate or its track** takes up its spoke; Create splits that part off the graph by itself.

### Decisions already taken (owner agreed the direction; defaults marked * are the planner's and may be changed)

1. One route per gate is replaced by "every rail gate in the group is reachable".
2. *Group membership is `ExchangeKey.of(gate)`: `NETWORK` access -> the gate's network id; `PUBLIC` -> one shared
   public key; `PRIVATE` -> the owner's id. This is a partition, so an exchange is well defined.
3. *Only gates with track run into them are on an exchange.
4. *One train in an exchange at a time. The bus is single track with no signals; the hold at the gate is the
   signal.
5. *A plain Dial no longer touches rails. The gate's `destination` (Set Route) stays, with one job left: it is
   where a **hand-driven** train (no schedule, so no planned path) is taken to be going.
6. A train still pays the entry gate's dial cost, and the gate still opens for it and shuts itself afterwards.

## Facts checked against Create 6.0.10 (decompiled from `Depends/create-1.21.1-6.0.10.jar`)

Trust these; re-check anything not listed here before relying on it.

- `TrackGraph.removeNode(LevelAccessor level, TrackNodeLocation location)` contains the only call to
  `TrackEdgePoint.invalidate(LevelAccessor)` on this path: `if (level != null) point.invalidate(level);`.
- `TrackEdgePoint.invalidateAt` does `BlockEntityBehaviour.get(level, blockEntityPos, TrackTargetingBehaviour.TYPE)`
  and hands the behaviour the point's data (name included) as migration data. `SingleBlockEntityEdgePoint` stores
  `blockEntityDimension`.
- `TrackPropagator.onRailAdded` removes only the **nearest existing node in each direction** from the added
  track, not the whole network. (`AGENTS.md` and the `RailPoints` class comment say "the connected network, out
  to 1000 nodes". That is wrong; correct both.)
- `ITrackBlock.walkConnectedTracks` and `getConnected` resolve the right level from the location's dimension
  themselves, so the graph walk across a portal is already correct.
- Curves are laid in code by Create's own `TrackPlacement`: both end tracks get `HAS_BE = true`, then
  `tte1.addConnection(curve); tte2.addConnection(curve.secondary());`. The constructor is
  `BezierConnection(Couple<BlockPos> positions, Couple<Vec3> starts, Couple<Vec3> axes, Couple<Vec3> normals,
  boolean primary, boolean girder, TrackMaterial material)`. `starts` come from
  `ITrackBlock.getCurveStart(level, pos, state, axis)`, normals from `getUpNormal`. Each axis points from its end
  **into** the curve, towards where the two lines meet. A 90-degree turn needs `turnSize >= 7`, where turn size
  is the distance from each curve start to that meeting point, minus 0.1.
- `TrackBlockEntity.addConnection` schedules the block's tick and, for the primary, lays Create's fake track
  blocks along the curve.
- `Navigation.currentPath` is a package-private `List<Couple<TrackNode>>`. It holds an entry only where the train
  has a **choice of branch** (`RailPreDial` found it empty on a plain line for that reason). Through an exchange
  there are always choices, so it will not be empty there.
- `DestinationInstruction` searches `train.graph.getPoints(EdgePointType.STATION)` and retries after a cooldown.

## Phase A: the level mixin (small; do first; ship even if B is abandoned)

1. New `mixin/rail/TrackGraphMixin` on `TrackGraph`, `@WrapOperation` on the `invalidate` call inside
   `removeNode`, in the style of `TrainMixin`. The mixin holds nothing but a call into `rail/RailPoints`.
2. New `RailPoints.levelFor(LevelAccessor given, TrackEdgePoint point, TrackNodeLocation removed)`:
   - not a `ServerLevel`: return `given` (client, schematics, ponder);
   - a `SingleBlockEntityEdgePoint` with a dimension: that dimension's `ServerLevel`;
   - otherwise (signals): the `ServerLevel` of `removed.getDimension()`;
   - any null on the way: return `given`. Fail open, never throw.
   If `blockEntityDimension` has no public getter, add an `@Accessor` mixin for it.
3. Register the mixin in `aerowarptics.mixins.json`.
4. Keep `RailPoints`' sweep as a safety net. Correct its class comment and the `AGENTS.md` entry.
5. Tests: the pure choice in `levelFor` if it can be split from the Create types; a `RailWiringTest` case that the
   mixin is registered and targets `removeNode`.
6. In game: with trace on, lay a lane beside a named station. Expect **no** "put N edge point(s) back on the
   graph" line (nothing left to repair) and the station still named and reachable by schedule at once.

## Phase B: prove a code-laid junction (a gate: stop and report if it fails)

Everything after this depends on Create accepting curves laid by code in the corridor dimension.

1. Behind a debug command (see how `/aerowarptics` debug commands are registered), lay in the corridor dimension:
   one straight run along X ending at `E`, a bus along Z at `x = E + 8`, and the two curves from the run's end
   track at `(E, y, z)` to the bus tracks at `(E + 8, y, z - 8)` and `(E + 8, y, z + 8)`.
   Mirror `TrackPlacement`: set the three end tracks with `HAS_BE = true`, build the `BezierConnection` from
   `getCurveStart` / `getUpNormal`, call `addConnection` on both ends, then `RailWorks.joinGraph` at each end.
   Chunks must be held block-ticking first (`RailWorks.holdCorridor` shows how, and why every chunk).
2. Pass means all of: one graph containing the run and both directions of the bus (read `create_tracks.dat` or
   Create's `/create dumpRailways`-style debug output); the curves render; a scheduled train driven through the
   gate reaches a station placed on a second run joined the same way; the world reloads with the junction intact.
3. If curves cannot be made to work after a fair attempt, **stop, write what failed in Status, and do not start
   Phase C.**

## Phase C: exchange model (pure code and saved data)

- `rail/ExchangeKey`: the partition in decision 2. Pure, unit tested, including a gate leaving a network.
- `rail/ExchangeLayout`: pure arithmetic, replacing `CorridorSlots` for new lanes.
  - Exchanges lie at **negative Z** (`zOrigin(e) = -(e + 1) * 1024`), so they can never overlap legacy corridors,
    which are all at positive Z.
  - Spoke `k` of an exchange runs along X at `zOrigin + k * PITCH`, `PITCH = 24`, `k < MAX_SPOKES = 16`.
  - West mouth and west track at `x = 0` and `x = 1`, as `CorridorSlots` has them. Spoke end at `x = length - 1`.
    Bus at `x = length - 1 + TURN`, `TURN = 8`.
  - `spokeAt(x, z)` and `exchangeAt(z)`: the inverse, used for occupancy and for reading a path.
  - An exchange fixes its `length` when it is created (`CorridorFit.requiredLength`), so every spoke meets the bus
    at the same X.
- `RailLane`: drop `far`, `farDimension`, `farCell`, `farStub`, `farHeading`; add `exchange` (int) and `spoke`
  (int) in place of `slot`. `load` must still read an old lane (it has `Slot` and maybe `Far*`) and return it
  marked legacy, keeping the old far fields somewhere so Phase F can take the old pieces up.
- `RailLaneState`: `PENDING` (spoke not laid or not bound yet), `READY`, `LEGACY`. Old names load as `LEGACY`.
- `RailLaneRegistry`: a saved map of exchange key -> `{index, length}`; `spokesOf(exchange)`; free-spoke and
  free-exchange allocation; remove `comingOutOf`, and `touching` becomes `ownedBy`.
- `RailGateLogic.admit` gains `exchangeFree` and a new `HOLD_EXCHANGE_BUSY`; add `GateFailure.RAIL_EXCHANGE_BUSY`
  with lang. `RailGateLogic.exitSpoke(...)`: a pure function over a list of plain `(inCorridor, x, z)` node pairs
  that returns the last spoke-end node entered that is not the entry spoke, or none.
- Tests for all of the above (`ExchangeLayoutTest`: no two spokes' curves overlap, turn size is at least 7,
  `spokeAt` inverts the layout; `RailLaneTest`: old NBT loads as legacy).

## Phase D: laying and taking up

In `RailWorks` (keep `bind`, `unbind`, `joinGraph`, `holdCorridor`'s every-chunk rule, and `RailPoints.disturbed()`
at every site that lays or takes up track; `RailWiringTest` pins those sites).

- `laySpoke(corridor, exchange, spoke, material)`: barrier floor, west mouth, straight track, the two curves, and
  bus track from this spoke's north curve end to its south curve end. Then fill the bus between this spoke and
  its nearest laid neighbour on each side. Floor under the bus and curves too (visitors walk there).
- `takeUpSpoke`: unbind the west track first (existing rule), remove the curves (`removeConnection` on both
  ends), the track and the floor. Leave bus track that other spokes still use. When an exchange has no spokes,
  clear its whole band and forget it.
- `holdExchange`: every chunk of the exchange's laid extent, each the centre of its own ticket.
- `RiftPortalTracks.fromGate`: allocate into the exchange for `ExchangeKey.of(gate)`; the "no route" and far-end
  parts go; refuse with a clear reason when the exchange is full. `relay` only has a near end now.
- Delete `layFar`, `takeUpFar`, `reroute`, `layBetween`, `exitSide`, `groundAlong`, and from `RailLaneMap`
  everything about the far end (`far`, `exitHeading`, aprons). Keep `RailLaneMap.near`. Keep the owed-stub
  `Cleanup` path: Phase F needs it.
- `RiftGateBlockEntity`: remove the `reroute` / `layBetween` calls and the rule that only the owner may dial
  elsewhere when the gate has lanes (dialling no longer moves track). Keep every "train in transit" guard on
  shutting or re-dialling, re-pointed at the new `inTransit`. A ring coming apart still tears its lanes down.
- **Regrouping**: in the existing 20-tick work loop, any lane whose gate's `ExchangeKey` no longer matches its
  exchange is moved (take up spoke, lay in the right exchange, re-bind the near track) once its near track is
  loaded and nothing is in transit. No hooks into the access screens are needed.

## Phase E: letting trains through

- New `mixin/rail/NavigationAccessor` (`@Accessor("currentPath")`). Accessor interfaces are the one kind of
  mixin-package type ordinary code may reference.
- `RailTransit.holds`, at the entry pane:
  - exit gate = the gate owning `RailGateLogic.exitSpoke(path)`; if the train has no path (hand-driven), the
    entry gate's `destination`, if that gate has a lane in the same exchange; otherwise hold with the existing
    "no route" reason;
  - `open` = entry gate is `OPEN` and connected to that exit gate; the request filed is `(entry, exit, lane)`;
  - `exchangeFree` = no other train in or admitted to this exchange.
  - A carriage already in the corridor is never held, exactly as now. That covers coming out at the exit.
- Occupancy is keyed by exchange (`ExchangeLayout.exchangeAt`), not slot. `inTransit(lane)`, `busy`,
  `runningThrough` follow. `arrived` announces at the exit gate's own lane track.
- `RailPreDial`: keep the geometry test for a lane's own track; drop the far-stub half; the gate asked to dial is
  the entry gate, to the exit read from the path.
- `CorridorWarden` and `CorridorDoor`: holds, rescue and eviction work per exchange. Each west mouth is still its
  own gate's door out. There is no east mouth any more; check every use.
- Dial panel (`ClientboundGateDialPacket`, `RailSummary`, the screen): "lanes coming out of this gate" goes;
  show lanes, trains waiting, trains running through.

## Phase F: worlds that already have lanes

A `LEGACY` lane is not ready (trains are held with the "lane building" reason). In the work loop, hold the ground
at its near track and at its old far stub; when both are loaded: take up the old far stub and far socket (the
existing owed-cleanup code), clear the old corridor, remove the lane, and turn the near track back into plain
straight track with a scheduled tick. The cell still holds a socket or pane, so Create's tick asks
`RiftPortalTracks.fromGate` again and a new-style lane is laid. Check in game that this re-ask really happens.

## Phase G: everything that describes it

`AGENTS.md` (rail invariants and "Current state"), `docs/rail-gates-plan.md` status, `CHANGELOG.md`, the handbook
and lang text about routes and Set Route (`docs/text-inventory.md` lists where text lives), config comments
(`RAIL_APRON_LENGTH` goes; add `gates.rail.maxSpokes` if `MAX_SPOKES` should be tunable below 16), and the
`debug/aerowarptics_test` `:rails` yard with `TestBenchTest`, which today checks each lane's far end.

## Verification

- `./gradlew build` with the JDK path from the owner's notes; read the output, the wrapper exits 0 on a
  `JAVA_HOME` error. Every phase adds tests; say plainly what could not be tested without a game.
- In game (Minecraft MCP; `AGENTS.md` and the test bench say how; never `/ride` a carriage, use a schedule and a
  Blaze Burner conductor; slow with `tick_control rate`, not `/tick freeze`):
  1. Three gates A, B, C in one group, a station on each side, one train scheduled A -> B -> C -> A. It completes
     the loop. Each entry gate opens to the right exit, charges, and shuts itself.
  2. While that runs, a player dials A to C and back. The schedule is unaffected.
  3. Break C's ring. C's station leaves the graph; A <-> B still runs.
  4. Two trains at once into one exchange: the second waits at its gate and then goes.
  5. A gate in another dimension in the group (cross-dimension config on).
  6. Change a gate from Public to Private: its spoke moves, schedules to it from public gates stop matching.
  7. Restart mid-transit. Reload a world saved with an old-style lane (Phase F).
  8. A hand-driven train through to the gate's Set Route.

## Known limits to state in the docs, not to solve

- A hand-driven train can steer to a different spoke on the bus and comes out at that gate without it opening.
- Throughput per exchange is one train at a time.
- A station that already lost its name to problem (1) in an existing world comes back unnamed; it must be renamed.

## Status

Recorded 2026-11-12 by the implementing session. `./gradlew build` is green (all tests pass). **Only Phases A, B and
the pure half of C were reached.** Phases D to G were not started, deliberately: see "Why it stopped" below.

### Phase A: the level mixin - built, unit tested, NOT seen in game

- `mixin/rail/TrackGraphMixin` wraps the `invalidate` call inside `TrackGraph.removeNode` (`@WrapOperation`, with a
  `@Local(argsOnly = true)` capture of the removed `TrackNodeLocation`) and calls `RailPoints.levelFor`. Registered in
  `aerowarptics.mixins.json` as a common mixin. `SingleBlockEntityEdgePoint` already has a public
  `getBlockEntityDimension()`, so no accessor mixin was needed.
- `RailPoints.levelFor`: non-`ServerLevel` -> the given level; a single-block point -> its own dimension's level;
  otherwise (signals) the removed node's dimension; any null or exception -> the given level.
- `RailPoints`' sweep is kept as the safety net. Its class comment and the `AGENTS.md` invariant are corrected (the
  "out to 1000 nodes" claim is gone; `onRailAdded` removes only the nearest node each way).
- **Deviation:** `MixinTargetTest.everyInjectionLandsOnExactlyOnePlaceInTheGame` insisted a wrap take only
  `(receiver, args, Operation)`. It now also allows trailing `@Local` captures after the `Operation`, each checked
  to be an argument type the target method has exactly once.
- Tests: `RailPointsTest` (the pure choice and the fail-open case),
  `RailWiringTest.theGraphMixinInvalidatesPointsInTheirOwnWorld`.
- **Seen in game:** only that the game starts with the mixin applied (the mixin config has `defaultRequire: 1`, so a
  mixin that failed to land would have stopped the load). **Not seen:** the point of it - a lane laid beside a
  named station with no "put N edge point(s) back" trace line. That needs a gate lane in a world with a named
  station; I did not build one.

### Phase B: a code-laid junction - PASSED in game

Built `rail/JunctionWorks` (lays a spoke, two curves and the bus exactly as `TrackPlacement` does: end tracks with
`HAS_BE`, a `BezierConnection` from `getCurveStart`/`getUpNormal`, `addConnection` on both ends with `secondary()`,
then `TrackPropagator.onRailAdded` at the three ends) and a debug command, `/aerowarptics rail junction
lay|report|stations|name|edges|trains|assembly|schedule|removetrains|clear` (operators; test aids, not player
features). It lays at negative Z, in exchange 0's band (z = -1024 and -1000), a run x = 1..47, a bus at x = 55 and
`TURN = 8`.

Seen in game (a fresh test world, Create 6.0.10 with this build):
- **One graph with the run and both directions of the bus.** `edges` lists every node with its outgoing edges; every
  link is present both ways, and a walk using Create's `TrackEdge.canTravelTo` goes spoke A -> south curve -> bus ->
  spoke B's north curve -> spoke B (the walk shows `REFUSED` on U-turns only).
- **The curves render** (a screenshot of both curves of the first spoke).
- **A scheduled train reaches a station on the second spoke.** Stations "Alpha" (spoke A) and "Bravo" (spoke B), a
  one-carriage train with a lit Blaze Burner conductor, schedule Alpha -> Bravo: it left Alpha, took the junction and
  stopped at Bravo (`IN_TRANSIT` with destination Bravo, then position 11.5 = the station). It was then unable to
  go back to Alpha, correctly: a single-ended train cannot turn round on a dead-end spoke.
- **The world reloads with the junction intact** (across about eight full game restarts in the same world): graph,
  stations, names and the train all came back.

Not tried in Phase B: the train going round the curves was seen by its state (position, destination and path read
from the command), not by eye; a train through a *gate* into the spoke (that is Phase D/E).

Traps found while testing, for whoever continues:
- A station left in assembly mode (`assembling=true`) makes `Navigation.search` return nothing for **every**
  destination on the train's graph (`GlobalStation.canNavigateVia` is false while assembling, and the search aborts
  when a point on its first edge refuses). `StationBlockEntity.assemble` does not leave assembly mode; the station
  had to be re-placed.
- A carriage built by code needs its **bogeys in the superglue** (a glue box from a bogey to the controls), the
  bogey directly beside the station track, and a **lit** Blaze Burner (`blaze=smouldering`; a cold one is not a
  conductor). The controls must face the train's assembly direction to count as forward controls.
- A fake player from the Minecraft MCP is placed in the overworld whatever dimension is asked for, and the MCP's
  `player_use` reports the corridor's blocks while acting on the overworld. Use the real player, and
  `execute in aerowarptics:rift_corridor run ...` for commands.
- A station can be set down by command in the corridor with
  `create:track_station{TargetTrack:[I;0,1,-2],TargetDirection:0b}` (note the `I;`: a plain list is silently
  zeroed); it joins the graph on its first tick. The two stations of a there-and-back run need opposite directions.

### Phase C: exchange model - the pure half only

Built, all unit tested (`ExchangeLayoutTest`, `RailGateLogicTest`):
- `rail/ExchangeKey`: the partition in decision 2, with the two fail-shut cases (Network access with no network is
  Private; Private with no owner is public) and a text form for saved data.
- `rail/ExchangeLayout`: `zOrigin`, `spokeZ`, `spokeEnd`, `busX`, `busMinZ/busMaxZ`, `turnSize()` (7.4), `spokeAt`,
  `exchangeAt`, `freeSpoke`, `freeExchange`, and `exitSpoke` over plain `(inCorridor, x, z)` nodes. The tests hold
  that exchanges are at negative Z only, no two spokes' curves overlap, `spokeAt` inverts the layout, and the turn
  is at least 7.
- `RailGateLogic.admit` has a new six-argument overload with `exchangeFree` and a new
  `Admission.HOLD_EXCHANGE_BUSY` (checked after the gate-shut hold); `GateFailure.RAIL_EXCHANGE_BUSY` with lang.
  `RailGateLogic.exitSpoke` delegates to `ExchangeLayout.exitSpoke`.

**Not built, and a deviation from the plan:** the reshaped `RailLane` (`exchange`/`spoke` in place of the far fields
and `slot`), `RailLaneState` (`PENDING`/`READY`/`LEGACY`), the registry's exchange map and the `ownedBy` rename. They
change the shape of every class that reads a lane, so they cannot land without Phases D and E rewriting the code that
uses them; changing them alone would have broken the working (legacy) lanes. Also `exitSpoke` lives in
`ExchangeLayout` (with a delegating method in `RailGateLogic`) and takes the exchange length and entry `Spoke` as well
as the path.

### Phases D, E, F, G: not started

**Why it stopped.** D (laying and taking up), E (letting trains through) and F (legacy lanes) replace the live lane
model and have to land together: removing `layFar`, the far fields and the route-per-gate rule breaks `RailTransit`,
`RailPreDial`, `CorridorWarden`, `CorridorDoor`, the dial packet and screen, `RiftGateBlockEntity` and about a dozen
test classes (`TestBenchTest` among them) at once, and the result only means something once a train has been run
through a real gate. I judged that beyond what could be done and verified properly in this session, and a
half-migrated rail model that compiles but does not run trains is worse than the working legacy one. Nothing in the
live lane path was changed: `RailWorks`, `RiftPortalTracks`, `RailTransit` and the rest behave as before, with
Phase A's mixin the only addition to the running code. `AGENTS.md`'s rail entries describe the legacy model
(correctly, as it still runs); only the Phase A invariant was edited.

**What D onward can reuse.** `JunctionWorks.laySpoke` is the proven way to lay a spoke's curves and its bus.
It lays the bus only between this spoke's own two curve ends, so Phase D still has to fill the bus between a spoke
and its nearest neighbours (in the test the 7 blocks between two spokes were filled with plain `ZO` track and joined
the graph). `ExchangeLayout` gives every coordinate. Nodes Create made: a spoke's end node at `x = length` (the east
edge of the last block), bus nodes at the curve ends, and an intermediate node every 16 blocks along straight runs.

### What remains unseen in game, and loose ends

- Phase A's actual effect (no repair line after a lane is laid beside a named station); a train through a gate into
  a spoke; every item of the Verification list, all of which depend on D-G.
- The test aids (`RailCommands`, `JunctionWorks`) stay in the tree; `JunctionWorks` is the basis of Phase D, and the
  command is operator-only. `JunctionWorks.laySpoke` lays no barrier floor, mouth blocks or bound west track: it is a
  junction proof, not the laying code.
- The test world used for Phase B, `neomcp_test`, was left in the owner's Prism instance, with the game running on
  this build.
