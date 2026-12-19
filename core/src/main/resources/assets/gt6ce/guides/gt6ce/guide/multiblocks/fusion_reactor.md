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

## Build

- **Outer torus & bridges:** **576** Tungstensteel Wall, **144** Large Iridium Coil, and **36** Stainless Steel Wall spanning the 5-layer ring.
- **Central hub:** 5×5×5 hub of **53** Galvanized Steel Wall and **50** Ventilation Unit around the CPU core and controller.
- **Central CPU core:** 3×3×3 interior of 27 cells inside the hub; requires **exactly 3** Versatile Quadcore Processor Unit, **12** Logic Quadcore Processor Unit, and **12** Control Quadcore Processor Unit **in any arrangement**. The 3D scene shows one valid example layout.
- **Controller:** centered on the front face of the central hub on the middle layer.

## Input & Output Ports

- **Item & fluid ports:** Tungstensteel Wall blocks on the two lower layers and two upper layers of the outer ring.
- **Energy input:** Tungstensteel Wall blocks on the middle layer of the outer ring accept **LU**, except the four outer cardinal outlets.
- **Energy output:** the four outer cardinal Tungstensteel Wall blocks on the middle layer of the outer ring emit **EU**.
