---
navigation:
  title: "Fusion Reactor"
  icon: "gt6ce:fusion_reactor_main"
  parent: "multiblocks/index.md"
  position: 420
item_ids:
  - gt6ce:fusion_reactor_main
---

# Fusion Reactor

Endgame **19×5×19** toroidal fusion reactor (5 layers tall). Continuous identical reactions retain their startup charge.

<gt6ce:MultiblockScene id="gt6ce:fusion_reactor_main" />

## Assembly & Parts

- **Outer torus & bridges:** **576** Tungstensteel Wall, **144** Large Iridium Coil, and **36** Stainless Steel Wall.
- **Central 5×5×5 hub:** **53** Galvanized Steel Wall, **50** Ventilation Unit, and the controller centered on the front face (middle layer).
- **Central 3×3×3 CPU core (27 cells):** requires **exactly 3** Versatile Quadcore Processor Unit, **12** Logic Quadcore Processor Unit, and **12** Control Quadcore Processor Unit — **in any arrangement** across the 27 core slots. The 3D scene shows one valid example layout.

## Ports

- **Energy input (LU):** Tungstensteel Wall blocks on the middle layer of the outer ring (except the four outer cardinal outlets).
- **Energy output (EU):** the four outer cardinal Tungstensteel Wall blocks on the middle layer of the outer ring.
- **Item & fluid I/O:** Tungstensteel Wall blocks on the two upper layers and two lower layers of the outer ring (all outer-ring layers except the middle layer).
