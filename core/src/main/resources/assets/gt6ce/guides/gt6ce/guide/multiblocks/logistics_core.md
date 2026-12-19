---
navigation:
  title: "Logistics Core"
  icon: "gt6ce:logistics_core"
  parent: "multiblocks/index.md"
  position: 410
item_ids:
  - gt6ce:logistics_core
---

# Logistics Core

Customizable **5×5×5** central controller for GregTech logistics routing networks (`EU` input: 256–1,024 EU/packet, recommended 512 EU).

<gt6ce:MultiblockScene id="gt6ce:logistics_core" />

## Build

- **Frame:** **44** Galvanized Steel Wall forming the 5×5×5 outer edges and corners.
- **Faces:** **53** Ventilation Unit filling the 3×3 centers of all six faces, minus the controller.
- **Core:** 3×3×3 interior of 27 customizable cells; each cell accepts any of the 5 Quadcore Processor Units **or** a Galvanized Steel Wall as a placeholder filler.
- **Controller:** centered on any face, facing outwards.

## Input & Output Ports

- **Energy input:** the 44 Galvanized Steel Wall frame blocks accept **EU** (256–1,024 EU/packet, recommended 512 EU).
- **Logistics ports:** the 53 Ventilation Unit face blocks provide network connections.

## Processor Constraints

- The core must provide **at least 1** of each of the four roles: **Logic**, **Control**, **Storage**, and **Conversion**.
- A Versatile Quadcore Processor Unit contributes **+1** to all four roles; each specialized processor contributes **+4** to its own role.
- **Logic** increases concurrent operations; **Control** increases cubic network range; **Storage** increases buffer size; **Conversion** increases transfer throughput.
