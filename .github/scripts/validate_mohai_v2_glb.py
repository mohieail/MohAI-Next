#!/usr/bin/env python3
"""Strict structural checks for the generated MohAI v2 GLB."""
import json, struct, sys
from pathlib import Path

path=Path(sys.argv[1])
raw=path.read_bytes()
if len(raw)<20 or raw[:4] != b"glTF":
    raise SystemExit("FAIL: not a GLB file")
magic,version,total=struct.unpack_from("<4sII",raw,0)
if version != 2 or total != len(raw):
    raise SystemExit("FAIL: invalid GLB header or length")
json_len=struct.unpack_from("<I",raw,12)[0]
doc=json.loads(raw[20:20+json_len])
nodes=doc.get("nodes",[])
node_names={n.get("name") for n in nodes}
required={
 "Hips","Spine","Chest","Neck","Head","Jaw",
 "LeftShoulder","RightShoulder","LeftUpperArm","RightUpperArm",
 "LeftForearm","RightForearm","LeftHand","RightHand",
 "LeftUpperLeg","RightUpperLeg","LeftLowerLeg","RightLowerLeg",
 "LeftAnkle","RightAnkle","LeftFoot","RightFoot","LeftToe","RightToe",
 "LeftThumb","LeftIndex","LeftMiddle","RightThumb","RightIndex","RightMiddle"
}
missing=required-node_names
if missing: raise SystemExit("FAIL: missing rig bones: "+", ".join(sorted(missing)))
# Approved humanoid silhouette and both independent torso displays.
required_character_nodes = {
    "Head_Shell", "Torso_Main_Chest_Armor", "Torso_Abdomen_Armor",
    "Pelvis_Armor", "Left_UpperArm_Armor", "Right_UpperArm_Armor",
    "Left_Thigh_Armor", "Right_Thigh_Armor", "Left_Boot", "Right_Boot",
    "Face_Display", "Face_Display_Turquoise_Rim", "Chest_Core_Light",
    "Abdomen_Display_Frame", "Abdomen_Display_Rim", "Abdomen_Display_Glass",
    "MohAI_Abdomen_Display_Text",
    "Back_Display_Frame", "Back_Display_Rim", "Back_Display_Glass",
    "MohAI_Back_Display_Text",
}
missing_character = required_character_nodes - node_names
if missing_character:
    raise SystemExit("FAIL: missing approved humanoid character parts: " + ", ".join(sorted(missing_character)))
if "MohAI_Bubble_Main_Shell" in node_names:
    raise SystemExit("FAIL: obsolete floating-bubble geometry is still present")

# Wearable accessories must be exported as independent, named mesh nodes.
accessory_nodes = [n.get("name", "") for n in nodes if n.get("name", "").startswith("Accessory_")]
required_accessory_prefixes = (
    "Accessory_Outfit_Formal_", "Accessory_Outfit_Sport_",
    "Accessory_Outfit_Casual_", "Accessory_Outfit_Space_",
    "Accessory_Shoes_Sport_", "Accessory_Shoes_Classic_", "Accessory_Shoes_Light_",
    "Accessory_Hat_Sport_", "Accessory_Hat_Formal_", "Accessory_Hat_Space_",
)
missing_accessories = [prefix for prefix in required_accessory_prefixes
                       if not any(name.startswith(prefix) for name in accessory_nodes)]
if missing_accessories:
    raise SystemExit("FAIL: missing wearable accessory meshes: " + ", ".join(missing_accessories))
if len(accessory_nodes) < 20:
    raise SystemExit(f"FAIL: expected at least 20 wearable mesh nodes, found {len(accessory_nodes)}")
# The permanent abdomen identity display must be present in the exported model.
required_display_nodes = {
    "Abdomen_Display_Frame",
    "Abdomen_Display_Rim",
    "Abdomen_Display_Glass",
    "MohAI_Abdomen_Display_Text",
}
missing_display = required_display_nodes - node_names
if missing_display:
    raise SystemExit("FAIL: missing MohAI abdomen display parts: " + ", ".join(sorted(missing_display)))
materials={m.get("name") for m in doc.get("materials",[])}
if "MohAI_Turquoise_Emission" not in materials:
    raise SystemExit("FAIL: GLB is missing named MohAI_Turquoise_Emission material")
clips={a.get("name") for a in doc.get("animations",[])}
expected={"Idle","Wave","Walk","Dance","Talk","Jump","Climb"}
if expected-clips: raise SystemExit("FAIL: missing animation clips: "+", ".join(sorted(expected-clips)))
if not doc.get("skins"): raise SystemExit("FAIL: GLB has no skin")
skin=doc["skins"][0]
if len(skin.get("joints",[])) < len(required):
    raise SystemExit("FAIL: skin does not contain the full humanoid rig")
joint_names={nodes[index].get("name") for index in skin.get("joints",[]) if index < len(nodes)}
if not required.issubset(joint_names):
    raise SystemExit("FAIL: required rig bones are not all bound to the skin")
# Only nodes explicitly bound to a glTF skin must carry joint/weight attributes.
# Static presentation meshes (e.g. a chest wordmark) are allowed to remain unskinned.
skinned_mesh_indices={n.get("mesh") for n in nodes if "skin" in n and "mesh" in n}
if not skinned_mesh_indices:
    raise SystemExit("FAIL: no mesh node is bound to a skin")
for mesh_index in skinned_mesh_indices:
    mesh=doc["meshes"][mesh_index]
    for primitive in mesh.get("primitives",[]):
        attrs=primitive.get("attributes",{})
        if "JOINTS_0" not in attrs or "WEIGHTS_0" not in attrs:
            raise SystemExit("FAIL: skinned mesh primitive missing JOINTS_0/WEIGHTS_0")
        for semantic in ("JOINTS_0", "WEIGHTS_0"):
            accessor_index=attrs[semantic]
            if accessor_index >= len(doc.get("accessors",[])) or doc["accessors"][accessor_index].get("count",0) == 0:
                raise SystemExit("FAIL: empty or invalid "+semantic+" accessor")
for clip in doc["animations"]:
    if not clip.get("channels") or not clip.get("samplers"):
        raise SystemExit("FAIL: empty animation clip: "+clip["name"])
print("MOHAI_V2_VALID", "bones=",len(required), "clips=",",".join(sorted(expected)), "meshes=",len(doc.get("meshes",[])), "accessories=",len(accessory_nodes), "front_display=present", "rear_display=present")
