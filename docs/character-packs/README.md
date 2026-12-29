# MohAI Character Packs (schema v2)

Character packs let users add a new avatar from **Settings → Robot customization → Robot shape** without changing the renderer or rebuilding/reinstalling MohAI.

## ZIP layout

Create a ZIP with `manifest.json` at its root and the GLB file referenced by `modelAsset`:

```text
my-character.zip
├── manifest.json
└── character.glb
```

Use a single self-contained GLB (textures embedded). Keep the ZIP under 100 MB and at most 100 entries.

## Manifest contract

```json
{
  "schemaVersion": 2,
  "characterId": "robot-dog-01",
  "displayName": "Robot Dog",
  "modelAsset": "character.glb",
  "rig": {
    "type": "quadruped",
    "version": 1,
    "requiredBones": ["Root", "Spine", "Neck", "Head"],
    "accessorySlots": ["Headwear", "UpperBody", "Footwear", "ChestBadge"]
  },
  "animations": ["Idle", "Wave", "Walk", "Dance", "Talk", "Jump", "Climb"],
  "face": {
    "expressions": [],
    "lipSync": false
  }
}
```

`requiredBones` must exactly match node names in the GLB and every declared bone must belong to the skin. The GLB must contain all animation names listed in `animations`, with non-empty channels and samplers. Every node bound to a skin must have JOINTS_0 and WEIGHTS_0 attributes.

## Animation contract

The renderer addresses clips by name. Use these stable names for the standard companion actions:

- `Idle`: idle / breathing
- `Wave`: greeting
- `Walk`: locomotion cycle
- `Dance`: expressive dance
- `Talk`: conversational gesture (jaw or face motion is model-specific)
- `Jump`: jump
- `Climb`: climbing / rope-show animation

The rig may be humanoid, quadruped, or another supported topology. The renderer does not hard-code bone names; each manifest declares its own skeleton. Future renderer features may add optional capability flags without breaking older packs.

## Install and safety

1. Export a GLB 2.0 file with embedded textures and skeletal animations.
2. Put it and `manifest.json` in the ZIP root.
3. In MohAI open Settings → Robot customization → Robot shape → Import character pack.
4. MohAI validates the archive paths, manifest, model file, bones, skin joints, skin attributes, and animation clips before installation.
5. The pack is copied into app-private storage. It is not uploaded to a server.

The importer rejects duplicate IDs, unsafe paths, missing clips/bones, malformed GLB headers, and oversized archives. Removing an installed pack and cloud-distributed signed packs are planned catalog features; they are not claimed as implemented in this version.
