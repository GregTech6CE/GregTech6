---
navigation:
  title: "Large Heat Exchanger"
  icon: "gt6ce:heat_exchanger_main"
  parent: "multiblocks/index.md"
  position: 150
item_ids:
  - gt6ce:heat_exchanger_main
---

# Large Heat Exchanger

Compact **3×2×3** thermal exchanger converting hot heat-carrying fluids into **HU** (rated **16,384 HU/t**, 100% efficiency).

<gt6ce:MultiblockScene id="gt6ce:heat_exchanger_main" />

## Assembly & Ports

- **Bottom layer (`y = 0`):** 3×3 ring of **8** Dense Tungsten Wall with the controller in the center (world-axis aligned).
- **Top layer (`y = 1`):** 3×3 ring of **8** Heat Transmitter with **1** Dense Tungsten Wall in the center.
- **Hot fluid input:** bottom layer walls.
- **Cooled fluid output:** exits through the controller block.
- **Heat output:** split evenly across the 8 Heat Transmitter on top.
