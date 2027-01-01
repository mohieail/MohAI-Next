#!/usr/bin/env python3
"""Build the official MohAI v2 humanoid mascot and its independent animation rig.

Run with:
  blender --background --python .github/scripts/build_mohai_v2_character.py -- --output app/src/main/assets/models/mohai-v2-rigged.glb
"""
import bpy, math, argparse, os
from mathutils import Vector

def args():
    import sys
    tail = sys.argv[sys.argv.index("--")+1:] if "--" in sys.argv else []
    p=argparse.ArgumentParser()
    p.add_argument("--output", required=True)
    return p.parse_args(tail)

def clear_scene():
    bpy.ops.object.select_all(action="SELECT")
    bpy.ops.object.delete(use_global=False)
    for datablocks in (bpy.data.meshes,bpy.data.curves,bpy.data.materials,bpy.data.actions,bpy.data.armatures):
        for block in list(datablocks):
            if block.users == 0: datablocks.remove(block)

def material(name, color, metallic=0.35, roughness=0.26, emission=None):
    m=bpy.data.materials.new(name); m.diffuse_color=(*color,1)
    m.use_nodes=True
    bs=m.node_tree.nodes.get("Principled BSDF")
    bs.inputs["Base Color"].default_value=(*color,1)
    bs.inputs["Metallic"].default_value=metallic
    bs.inputs["Roughness"].default_value=roughness
    if emission:
        emission_socket = bs.inputs.get("Emission Color") or bs.inputs.get("Emission")
        if emission_socket:
            emission_socket.default_value=(*emission,1)
        if bs.inputs.get("Emission Strength"):
            bs.inputs["Emission Strength"].default_value=1.8
    return m

def make_rig():
    data=bpy.data.armatures.new("MohAI_FullBody_Rig_v2")
    arm=bpy.data.objects.new("MohAI_Rig",data); bpy.context.collection.objects.link(arm)
    bpy.context.view_layer.objects.active=arm; arm.select_set(True)
    bpy.ops.object.mode_set(mode="EDIT")
    specs={
      "Hips":((0,0,.95),(0,0,1.25),None),
      "Spine":((0,0,1.25),(0,0,1.52),"Hips"),
      "Chest":((0,0,1.52),(0,0,1.80),"Spine"),
      "Neck":((0,0,1.80),(0,0,2.08),"Chest"),
      "Head":((0,0,2.08),(0,0,2.55),"Neck"),
      "Jaw":((0,-.02,2.04),(0,-.02,1.98),"Head"),
    }
    for side,label in [(-1,"Left"),(1,"Right")]:
      specs[label+"Shoulder"]=((side*.42,0,1.78),(side*.62,0,1.65),"Chest")
      specs[label+"UpperArm"]=((side*.62,0,1.65),(side*.72,0,1.40),label+"Shoulder")
      specs[label+"Forearm"]=((side*.72,0,1.40),(side*.78,0,1.08),label+"UpperArm")
      specs[label+"Hand"]=((side*.78,0,1.08),(side*.80,0,.92),label+"Forearm")
      specs[label+"Thumb"]=((side*.72,-.03,1.00),(side*.68,-.04,.91),label+"Hand")
      specs[label+"Index"]=((side*.78,-.03,.96),(side*.78,-.04,.87),label+"Hand")
      specs[label+"Middle"]=((side*.84,-.03,.96),(side*.85,-.04,.87),label+"Hand")
      specs[label+"UpperLeg"]=((side*.22,0,.95),(side*.23,0,.52),"Hips")
      specs[label+"LowerLeg"]=((side*.23,0,.52),(side*.23,0,.20),label+"UpperLeg")
      specs[label+"Ankle"]=((side*.23,0,.20),(side*.23,-.08,.04),label+"LowerLeg")
      specs[label+"Foot"]=((side*.23,-.04,.10),(side*.23,-.28,.07),label+"Ankle")
      specs[label+"Toe"]=((side*.23,-.28,.07),(side*.23,-.40,.06),label+"Foot")
    bones={}
    for name,(head,tail,parent) in specs.items():
      b=data.edit_bones.new(name); b.head=head; b.tail=tail; bones[name]=b
    for name,(_,_,parent) in specs.items():
      if parent: bones[name].parent=bones[parent]
    bpy.ops.object.mode_set(mode="OBJECT")
    arm.show_in_front=True
    return arm

def attach(obj, arm, bone, mat):
    if mat: obj.data.materials.append(mat)
    if obj.type=="MESH":
      for p in obj.data.polygons: p.use_smooth=True
      vg=obj.vertex_groups.new(name=bone)
      vg.add(list(range(len(obj.data.vertices))),1.0,"REPLACE")
      mod=obj.modifiers.new("MohAI_Rig_Deform","ARMATURE"); mod.object=arm
      obj.parent=arm
    elif obj.type=="FONT":
      obj.parent=arm
      obj.parent_type="BONE"; obj.parent_bone=bone
    return obj

def uv(name, loc, scale, bone, arm, mat, segments=32, rings=20):
    bpy.ops.mesh.primitive_uv_sphere_add(segments=segments, ring_count=rings, location=loc)
    o=bpy.context.object; o.name=name; o.scale=scale
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    return attach(o,arm,bone,mat)

def cube(name, loc, scale, bone, arm, mat, bevel=.08):
    bpy.ops.mesh.primitive_cube_add(size=1, location=loc)
    o=bpy.context.object; o.name=name; o.dimensions=scale
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    if bevel:
      mod=o.modifiers.new("Soft_Rounded_Edges","BEVEL"); mod.width=bevel; mod.segments=5
      o.modifiers.new("Weighted_Corner_Normals","WEIGHTED_NORMAL")
    return attach(o,arm,bone,mat)

def cylinder(name, a, b, radius, bone, arm, mat, vertices=32):
    a,b=Vector(a),Vector(b); d=b-a
    bpy.ops.mesh.primitive_cylinder_add(vertices=vertices, radius=radius, depth=d.length, location=(a+b)/2)
    o=bpy.context.object; o.name=name; o.rotation_mode="QUATERNION"
    o.rotation_quaternion=d.to_track_quat("Z","Y")
    bpy.ops.object.transform_apply(location=False, rotation=True, scale=True)
    return attach(o,arm,bone,mat)

def torus(name, loc, major, minor, bone, arm, mat, rotation=(math.pi/2,0,0)):
    bpy.ops.mesh.primitive_torus_add(major_radius=major, minor_radius=minor, major_segments=40, minor_segments=12, location=loc, rotation=rotation)
    o=bpy.context.object; o.name=name
    return attach(o,arm,bone,mat)

def text_badge(arm, mat):
    # Convert the small chest wordmark to a real mesh before glTF export.
    # glTF exporters do not consistently preserve Blender text-curve objects.
    c=bpy.data.curves.new("MohAI_Chest_Insignia","FONT")
    c.body="MohAI"; c.size=.105; c.extrude=.001
    o=bpy.data.objects.new("MohAI_Chest_Badge",c)
    bpy.context.collection.objects.link(o)
    o.location=(-.16,-.445,1.43); o.rotation_euler=(math.pi/2,0,0)
    bpy.context.view_layer.objects.active=o
    o.select_set(True)
    bpy.ops.object.convert(target="MESH")
    o=bpy.context.object
    o.name="MohAI_Chest_Badge"
    o.parent=arm; o.parent_type="BONE"; o.parent_bone="Chest"
    o.data.materials.append(mat)
    for polygon in o.data.polygons:
        polygon.use_smooth=True
    return o

def build_body(arm):
    # MohAI Bubble: a complete redesign around one elegant, floating pearl orb.
    # The old humanoid torso/head/legs are intentionally not built. The existing
    # rig remains compatible with Android animation and accessory selection.
    pearl = material("Pearl_White_Ceramic", (.84,.90,.98), .38, .19)
    pearl_light = material("Pearl_Highlight", (.97,.98,1.0), .28, .16)
    graphite = material("Graphite_Joints", (.012,.025,.043), .72, .20)
    cyan = material("MohAI_Turquoise_Emission", (.0,.66,.82), .20, .16, (.0,.85,1.0))
    cyan_dark = material("Turquoise_Enamel", (.0,.25,.34), .42, .20)
    screen = material("Face_Black_Glass", (.001,.006,.018), .48, .07)
    rubber = material("Hover_Pod_Dark", (.008,.018,.028), .30, .34)

    # Main silhouette: one large, softly rounded, high-quality floating bubble.
    uv("MohAI_Bubble_Main_Shell", (0,0,1.43), (.72,.56,.78), "Chest", arm, pearl, 64, 40)
    uv("MohAI_Bubble_Inner_Light", (0,-.025,1.46), (.665,.515,.72), "Chest", arm, pearl_light, 56, 36)
    # The thin equatorial energy seam makes the orb read as a designed robot,
    # not a plain sphere. It stays behind the front display.
    torus("MohAI_Bubble_Equator_Ring", (0,0,1.43), .625, .022, "Chest", arm, cyan_dark, rotation=(0,0,0))
    torus("MohAI_Bubble_Upper_Orbit", (0,0,1.52), .685, .012, "Chest", arm, pearl_light, rotation=(math.radians(18),0,0))

    # Large curved black face window integrated into the orb.
    uv("Head_Shell", (0,-.455,1.75), (.485,.075,.335), "Chest", arm, pearl_light, 48, 32)
    uv("Face_Display", (0,-.515,1.75), (.445,.055,.295), "Chest", arm, screen, 48, 32)
    torus("Face_Display_Turquoise_Rim", (0,-.515,1.75), .445, .018, "Chest", arm, cyan, rotation=(math.pi/2,0,0))
    for x, side in [(-.19,"L"),(.19,"R")]:
        uv("Eye_Inner_Glass_"+side, (x,-.572,1.79), (.105,.022,.115), "Chest", arm, cyan_dark, 32, 20)
        uv("Eye_Pupil_"+side, (x,-.590,1.79), (.061,.014,.076), "Chest", arm, cyan, 32, 20)
        uv("Eye_Glint_"+side, (x-.025,-.604,1.825), (.022,.009,.024), "Chest", arm, pearl_light, 16, 12)
    uv("Smile", (0,-.577,1.59), (.115,.018,.026), "Chest", arm, cyan, 28, 16)

    # A refined antenna and luminous floating crown.
    uv("Antenna_Base", (0,0,2.17), (.12,.12,.07), "Head", arm, graphite)
    cylinder("Antenna_Stem", (0,0,2.18), (0,0,2.37), .025, "Head", arm, graphite, 24)
    uv("Antenna_Lamp_Core", (0,0,2.41), (.075,.075,.075), "Head", arm, cyan, 32, 20)
    torus("Antenna_Lamp_Rim", (0,0,2.41), .087, .012, "Head", arm, pearl_light, rotation=(0,0,0))

    # Circular chest reactor remains a distinct feature, scaled for the orb body.
    uv("Chest_Core_Housing", (0,-.535,1.20), (.17,.035,.17), "Chest", arm, graphite)
    torus("Chest_Core_Ring", (0,-.565,1.20), .132, .024, "Chest", arm, cyan, rotation=(math.pi/2,0,0))
    uv("Chest_Core_Light", (0,-.575,1.20), (.095,.022,.095), "Chest", arm, cyan, 28, 18)

    # Larger, readable Moh AI identity panel on the lower front of the bubble.
    cube("Abdomen_Display_Frame", (0,-.435,1.00), (.49,.075,.235), "Chest", arm, graphite, .075)
    cube("Abdomen_Display_Rim", (0,-.478,1.00), (.445,.035,.195), "Chest", arm, cyan_dark, .055)
    cube("Abdomen_Display_Glass", (0,-.500,1.00), (.405,.018,.155), "Chest", arm, screen, .045)
    label_curve = bpy.data.curves.new("MohAI_Abdomen_Display_Text", "FONT")
    label_curve.body = "Moh AI"
    label_curve.size = .112
    label_curve.align_x = "CENTER"
    label_curve.align_y = "CENTER"
    label_curve.extrude = .0015
    label = bpy.data.objects.new("MohAI_Abdomen_Display_Text", label_curve)
    bpy.context.collection.objects.link(label)
    label.location = (0,-.513,1.00)
    label.rotation_euler = (math.pi/2,0,0)
    bpy.context.view_layer.objects.active = label
    label.select_set(True)
    bpy.ops.object.convert(target="MESH")
    label = bpy.context.object
    label.name = "MohAI_Abdomen_Display_Text"
    label.parent = arm
    label.parent_type = "BONE"
    label.parent_bone = "Chest"
    label.data.materials.append(cyan)

    # Compact articulated side arms emerge from the orb; they remain expressive.
    for side, label in [(-1,"Left"),(1,"Right")]:
        uv(label+"_Shoulder_Joint", (side*.59,0,1.62), (.145,.15,.15), label+"Shoulder", arm, graphite)
        uv(label+"_Shoulder_Armor", (side*.64,-.015,1.64), (.17,.19,.19), label+"Shoulder", arm, pearl_light)
        torus(label+"_Shoulder_Light_Ring", (side*.67,-.02,1.64), .105, .018, label+"Shoulder", arm, cyan, rotation=(0,math.pi/2,0))
        cylinder(label+"_UpperArm_Core", (side*.68,0,1.60), (side*.86,0,1.43), .075, label+"UpperArm", arm, graphite, 24)
        uv(label+"_UpperArm_Armor", (side*.78,-.01,1.51), (.105,.12,.16), label+"UpperArm", arm, pearl, 28, 18)
        uv(label+"_Elbow_Joint", (side*.86,0,1.43), (.085,.09,.085), label+"Forearm", arm, graphite)
        cylinder(label+"_Forearm_Core", (side*.87,0,1.42), (side*1.00,-.015,1.30), .055, label+"Forearm", arm, graphite, 20)
        uv(label+"_Forearm_Armor", (side*.94,-.025,1.35), (.085,.10,.12), label+"Forearm", arm, pearl_light)
        torus(label+"_Wrist_Ring", (side*1.00,-.015,1.30), .065, .016, label+"Hand", arm, cyan, rotation=(0,math.pi/2,0))
        uv(label+"_Palm", (side*1.04,-.025,1.27), (.105,.10,.105), label+"Hand", arm, pearl_light)
        uv(label+"_Finger_Tip_1", (side*1.12,-.04,1.22), (.035,.035,.045), label+"Index", arm, graphite, 16, 12)
        uv(label+"_Finger_Tip_2", (side*1.10,-.04,1.31), (.035,.035,.045), label+"Middle", arm, graphite, 16, 12)

    # Two compact anti-gravity pods replace the old humanoid legs and boots.
    # Their cyan exhaust rings visually lift the main orb off the screen.
    for side, label in [(-1,"L"),(1,"R")]:
        uv("Hover_Pod_"+label+"_Housing", (side*.29,0,.53), (.19,.22,.14), "Chest", arm, graphite)
        uv("Hover_Pod_"+label+"_Pearl_Cap", (side*.29,-.015,.57), (.16,.19,.095), "Chest", arm, pearl_light)
        torus("Hover_Pod_"+label+"_Glow_Ring", (side*.29,0,.43), .125, .022, "Chest", arm, cyan, rotation=(0,0,0))
        uv("Hover_Pod_"+label+"_Light", (side*.29,-.01,.42), (.075,.075,.035), "Chest", arm, cyan, 24, 14)

    # Wearables become bubble-compatible floating shell trims, crown styles and pod skins.
    outfit_specs = [
        ("Formal", (.12,.19,.31), (.90,.72,.60)),
        ("Sport", (.04,.30,.42), (.75,.92,.80)),
        ("Casual", (.20,.12,.08), (.88,.78,.66)),
        ("Space", (.08,.24,.36), (.78,.86,.98)),
    ]
    for variant, tint, highlight in outfit_specs:
        outer = material("Accessory_"+variant+"_Fabric", tint, .18, .42)
        trim = material("Accessory_"+variant+"_Trim", highlight, .28, .30)
        torus("Accessory_Outfit_"+variant+"_Torso", (0,0,1.32), .665, .045, "Chest", arm, outer, rotation=(0,0,0))
        torus("Accessory_Outfit_"+variant+"_ChestTrim", (0,0,1.32), .69, .018, "Chest", arm, trim, rotation=(0,0,0))
        for side, label in [(-1,"L"),(1,"R")]:
            uv("Accessory_Outfit_"+variant+"_Shoulder_"+label, (side*.62,-.01,1.63), (.19,.20,.18), "Chest", arm, outer, 24, 16)

    hat_white = material("Accessory_Hat_White", (.82,.88,.96), .35, .25)
    hat_dark = material("Accessory_Hat_Dark", (.025,.07,.12), .45, .28)
    hat_cyan = material("Accessory_Hat_Cyan", (.0,.45,.58), .30, .22, (.0,.5,.7))
    uv("Accessory_Hat_Sport_Crown", (0,0,2.20), (.34,.29,.13), "Head", arm, hat_cyan)
    cube("Accessory_Hat_Sport_Visor", (0,-.22,2.15), (.50,.25,.045), "Head", arm, hat_dark, .035)
    cylinder("Accessory_Hat_Formal_Crown", (0,0,2.16), (0,0,2.29), .27, "Head", arm, hat_dark, 40)
    cylinder("Accessory_Hat_Formal_Brim", (0,0,2.15), (0,0,2.18), .35, "Head", arm, hat_white, 40)
    uv("Accessory_Hat_Space_Dome", (0,0,2.17), (.48,.43,.20), "Head", arm, hat_white)
    torus("Accessory_Hat_Space_Rim", (0,0,2.12), .43, .035, "Head", arm, hat_cyan, rotation=(0,0,0))

    shoe_sport = material("Accessory_Shoe_Sport", (.02,.12,.19), .35, .30)
    shoe_classic = material("Accessory_Shoe_Classic", (.16,.08,.035), .38, .30)
    shoe_light = material("Accessory_Shoe_Light", (.0,.52,.66), .25, .20, (.0,.8,1.0))
    for side, label in [(-1,"L"),(1,"R")]:
        uv("Accessory_Shoes_Sport_"+label, (side*.29,-.01,.55), (.20,.23,.12), "Chest", arm, shoe_sport)
        uv("Accessory_Shoes_Classic_"+label, (side*.29,-.01,.55), (.20,.23,.12), "Chest", arm, shoe_classic)
        uv("Accessory_Shoes_Light_"+label, (side*.29,-.01,.55), (.20,.23,.12), "Chest", arm, shoe_light)

    return {"pearl":pearl, "graphite":graphite, "cyan":cyan, "screen":screen, "rubber":rubber}

def animate(arm):
    bpy.context.scene.render.fps=24
    specs={
      "Idle":{"Head":(0,2,0),"Spine":(0,0,1)},
      "Wave":{"RightShoulder":(0,0,-18),"RightUpperArm":(0,0,-68),"RightForearm":(0,0,32),"Head":(0,5,0)},
      "Walk":{"LeftUpperLeg":(-22,0,0),"RightUpperLeg":(22,0,0),"LeftShoulder":(14,0,0),"RightShoulder":(-14,0,0)},
      "Dance":{"Spine":(0,0,-12),"LeftUpperArm":(0,0,-48),"RightUpperArm":(0,0,48),"LeftUpperLeg":(-16,0,0),"RightUpperLeg":(16,0,0),"Head":(0,-10,0)},
      "Talk":{"Head":(0,3,0),"Jaw":(8,0,0),"Spine":(2,0,0),"RightShoulder":(0,0,-5)},
      "Jump":{"Hips":(-8,0,0),"LeftUpperLeg":(-30,0,0),"RightUpperLeg":(-30,0,0),"LeftShoulder":(0,0,-42),"RightShoulder":(0,0,42)},
      "Climb":{"LeftShoulder":(0,0,-55),"RightShoulder":(0,0,55),"LeftUpperLeg":(-22,0,0),"RightUpperLeg":(22,0,0),"LeftForearm":(0,0,22),"RightForearm":(0,0,-22)}
    }
    for name,pose in specs.items():
      action=bpy.data.actions.new("MohAI_"+name)
      arm.animation_data_create()
      arm.animation_data.action=action
      for frame,phase in [(1,0),(13,1),(25,0),(37,-1),(49,0)]:
        for bone_name,angles in pose.items():
          pb=arm.pose.bones.get(bone_name)
          if not pb: continue
          pb.rotation_mode="XYZ"
          factor=phase if name in ("Idle","Walk","Dance","Talk","Climb") else (1 if frame==13 else (-1 if frame==37 else 0))
          pb.rotation_euler=tuple(math.radians(v*factor) for v in angles)
          pb.keyframe_insert(data_path="rotation_euler",frame=frame,group=bone_name)
          if bone_name == "Hips":
            if name == "Jump":
              pb.location = (0, 0, 0.22 * max(0, factor))
            elif name == "Climb":
              pb.location = (0, 0, 0.06 * phase)
            else:
              pb.location = (0, 0, 0)
            pb.keyframe_insert(data_path="location", frame=frame, group=bone_name)
      arm.animation_data.action=None
      track=arm.animation_data.nla_tracks.new(); track.name=name
      strip=track.strips.new(name,1,action); strip.action_frame_end=49
    bpy.context.scene.frame_start=1; bpy.context.scene.frame_end=49

def main():
    opt=args(); out=os.path.abspath(opt.output); os.makedirs(os.path.dirname(out),exist_ok=True)
    clear_scene(); arm=make_rig(); build_body(arm); animate(arm)
    # Add small presentation metadata to the rig object.
    arm["character_id"]="mohai-original"; arm["rig_version"]=2
    arm["required_clips"]="Idle,Wave,Walk,Dance,Talk,Jump,Climb"
    bpy.ops.object.select_all(action="DESELECT"); arm.select_set(True); bpy.context.view_layer.objects.active=arm
    bpy.ops.export_scene.gltf(
      filepath=out, export_format="GLB", export_animations=True,
      export_nla_strips=True, export_animation_mode="NLA_TRACKS",
      export_skins=True, export_apply=True,
      export_yup=True, export_materials="EXPORT"
    )
    print("MOHAI_V2_EXPORTED",out,os.path.getsize(out))

if __name__=="__main__":
    main()
