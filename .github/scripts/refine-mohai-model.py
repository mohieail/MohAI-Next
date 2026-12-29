#!/usr/bin/env python3
"""Rig-preserving proportion refinement for the MohAI GLB mascot.

This build-time pass changes only mesh POSITION accessors. It preserves the
skeleton, skin weights, inverse bind matrices, animation clips and materials.
"""
import json
import struct
import sys
from pathlib import Path

source = Path("app/src/main/assets/models/mohai-main-rigged.glb")
raw = source.read_bytes()
if raw[:4] != b"glTF":
    raise SystemExit("MohAI model is not a GLB file")
_, version, total = struct.unpack_from("<4sII", raw, 0)
if version != 2 or total != len(raw):
    raise SystemExit("Malformed or unsupported GLB header")
json_len, json_type = struct.unpack_from("<I4s", raw, 12)
if json_type != b"JSON":
    raise SystemExit("Missing GLB JSON chunk")
json_start = 20
json_end = json_start + json_len
document = json.loads(raw[json_start:json_end].decode("utf-8"))
bin_len, bin_type = struct.unpack_from("<I4s", raw, json_end)
if bin_type != b"BIN\\x00":
    raise SystemExit("Missing GLB binary chunk")
bin_start = json_end + 8
binary = bytearray(raw[bin_start:bin_start + bin_len])

refinements = {
    **{name: ((0.90, 0.94, 0.94), (0.0, 0.0, 0.0)) for name in (
        "head", "visor", "eye_L", "eye_R", "iris_L", "iris_R",
        "pupil_L", "pupil_R", "smile_0", "smile_1", "smile_2",
        "smile_3", "smile_4", "smile_5", "smile_6")},
    "torso": ((1.12, 1.08, 1.10), (0.0, 1.35, 0.0)),
    "chest_plate": ((1.12, 1.06, 1.08), (0.0, 1.40, 0.0)),
    "chest_screen": ((1.08, 1.04, 1.05), (0.0, 1.42, 0.0)),
    "core": ((1.05, 1.05, 1.05), (0.0, 1.42, 0.0)),
    **{name: ((1.08, 1.00, 1.08), (0.0, 0.0, 0.0)) for name in (
        "shoulder_L", "shoulder_R", "arm_L", "arm_R", "hand_L", "hand_R",
        "leg_L", "leg_R", "boot_L", "boot_R")},
}
accessors = document["accessors"]
views = document["bufferViews"]
changed = []
for mesh in document.get("meshes", []):
    name = mesh.get("name", "")
    if name not in refinements:
        continue
    scale, pivot = refinements[name]
    for primitive in mesh.get("primitives", []):
        index = primitive.get("attributes", {}).get("POSITION")
        if index is None:
            continue
        accessor = accessors[index]
        if accessor.get("componentType") != 5126 or accessor.get("type") != "VEC3":
            raise SystemExit("Unexpected POSITION accessor format: " + name)
        view = views[accessor["bufferView"]]
        if view.get("byteStride"):
            raise SystemExit("Unexpected interleaved POSITION accessor: " + name)
        offset = view.get("byteOffset", 0) + accessor.get("byteOffset", 0)
        sx, sy, sz = scale
        px, py, pz = pivot
        minimum = [float("inf")] * 3
        maximum = [float("-inf")] * 3
        for vertex in range(accessor["count"]):
            pos = offset + vertex * 12
            x, y, z = struct.unpack_from("<3f", binary, pos)
            x, y, z = px + (x-px)*sx, py + (y-py)*sy, pz + (z-pz)*sz
            struct.pack_into("<3f", binary, pos, x, y, z)
            for axis, value in enumerate((x, y, z)):
                minimum[axis] = min(minimum[axis], value)
                maximum[axis] = max(maximum[axis], value)
        accessor["min"], accessor["max"] = minimum, maximum
        changed.append(name)

if len(changed) < 20:
    raise SystemExit("Expected at least 20 refined meshes; found " + str(len(changed)))
json_chunk = json.dumps(document, separators=(",", ":"), ensure_ascii=False).encode("utf-8")
json_chunk += b" " * ((4 - len(json_chunk) % 4) % 4)
binary_chunk = bytes(binary)
binary_chunk += b"\\x00" * ((4 - len(binary_chunk) % 4) % 4)
output = bytearray(struct.pack("<4sII", b"glTF", 2, 12 + 8 + len(json_chunk) + 8 + len(binary_chunk)))
output += struct.pack("<I4s", len(json_chunk), b"JSON") + json_chunk
output += struct.pack("<I4s", len(binary_chunk), b"BIN\\x00") + binary_chunk
source.write_bytes(output)

# Re-open the written GLB and verify all five animation clips remain present.
written_json_len = struct.unpack_from("<I", output, 12)[0]
verified = json.loads(bytes(output[20:20 + written_json_len]).decode("utf-8"))
clips = [clip.get("name") for clip in verified.get("animations", [])]
expected = ["Idle", "Wave", "Walk", "Dance", "Talk"]
if clips != expected or len(verified.get("skins", [])) != 1:
    raise SystemExit("Rig/animation preservation check failed: " + repr(clips))
print("Refined meshes:", ", ".join(changed))
print("Preserved clips:", ", ".join(clips))
print("Refined GLB bytes:", len(output))
