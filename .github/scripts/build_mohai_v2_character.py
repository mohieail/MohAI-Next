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
    c=bpy.data.curves.new("MohAI_Chest_Insignia","FONT"); c.body="MohAI"; c.size=.105; c.extrude=.001
    o=bpy.data.objects.new("MohAI_Chest_Badge",c); bpy.context.collection.objects.link(o)
    o.location=(-.16,-.445,1.43); o.rotation_euler=(math.pi/2,0,0)
    o.parent=arm; o.parent_type="BONE"; o.parent_bone="Chest"; o.data.materials.append(mat)

def build_body(arm):
    pearl=material("Pearl_White_Ceramic",(.82,.88,.97),.52,.22)
    graphite=material("Graphite_Joints",(.018,.045,.075),.72,.24)
    cyan=material("MohAI_Turquoise_Emission",(.0,.72,.88),.25,.18,(.0,.8,1.0))
    screen=material("Face_Black_Glass",(.004,.012,.028),.35,.10)
    rubber=material("Sole_Rubber",(.012,.025,.04),.18,.48)
    # Main body and waist
    uv("Torso_Armor",(0,0,1.55),(.43,.31,.48),"Chest",arm,pearl)
    uv("Abdomen_Actuator",(0,0,1.16),(.30,.27,.22),"Spine",arm,graphite)
    uv("Pelvis_Armor",(0,0,.98),(.34,.29,.20),"Hips",arm,pearl)
    # Head shell and dark face window
    uv("Head_Shell",(0,0,2.18),(.49,.39,.43),"Head",arm,pearl,48,32)
    cube("Face_Display",(0,-.342,2.18),(.77,.075,.49),"Head",arm,screen,.16)
    for x,side in [(-.18,"L"),(.18,"R")]:
      uv("Eye_Ring_"+side,(x,-.388,2.22),(.095,.025,.12),"Head",arm,cyan,32,20)
      uv("Eye_Pupil_"+side,(x,-.414,2.22),(.047,.018,.067),"Head",arm,screen,24,16)
      uv("Eye_Glint_"+side,(x-.018,-.434,2.255),(.018,.012,.024),"Head",arm,pearl,16,12)
      cylinder("Eyebrow_"+side,(x-.075,-.39,2.37),(x+.075,-.39,2.37),.014,"Head",arm,cyan,20)
    uv("Smile",(0,-.402,2.00),(.105,.025,.035),"Jaw",arm,cyan,24,16)
    uv("Mouth_Inner",(0,-.394,2.005),(.075,.018,.022),"Jaw",arm,screen,24,16)
    # Antenna
    cylinder("Antenna_Stem",(0,0,2.56),(0,0,2.79),.035,"Head",arm,graphite)
    uv("Antenna_Lamp",(0,0,2.83),(.09,.09,.09),"Head",arm,cyan)
    uv("Antenna_Base",(0,0,2.55),(.14,.12,.055),"Head",arm,graphite)
    # Ear modules and cyan rings
    for side in [-1,1]:
      uv("Audio_Module",(side*.48,0,2.17),(.13,.20,.22),"Head",arm,graphite)
      uv("Audio_Cyan_Ring",(side*.54,-.01,2.17),(.055,.15,.16),"Head",arm,cyan)
    # Chest core and small name mark
    uv("Chest_Core_Dark",(0,-.285,1.60),(.17,.045,.17),"Chest",arm,graphite)
    uv("Chest_Core_Light",(0,-.326,1.60),(.115,.025,.115),"Chest",arm,cyan)
    text_badge(arm,cyan)
    # Arms: shoulder caps, segmented upper/lower arms, articulated hands/fingers
    for side,label in [(-1,"Left"),(1,"Right")]:
      uv(label+"_Shoulder_Pad",(side*.48,-.015,1.77),(.19,.22,.20),label+"Shoulder",arm,pearl)
      uv(label+"_Shoulder_Light",(side*.56,-.18,1.77),(.075,.035,.09),label+"Shoulder",arm,cyan)
      cylinder(label+"_UpperArm",(side*.62,0,1.66),(side*.72,0,1.42),.105,label+"UpperArm",arm,graphite)
      uv(label+"_Bicep_Armor",(side*.67,-.015,1.55),(.14,.16,.23),label+"UpperArm",arm,pearl)
      cylinder(label+"_Forearm",(side*.72,0,1.42),(side*.78,0,1.10),.105,label+"Forearm",arm,pearl)
      uv(label+"_Forearm_Cuff",(side*.78,-.01,1.14),(.12,.14,.10),label+"Forearm",arm,cyan)
      uv(label+"_Palm",(side*.80,-.02,.99),(.13,.12,.14),label+"Hand",arm,graphite)
      cylinder(label+"_Thumb_Geometry",(side*.72,-.04,1.00),(side*.68,-.05,.91),.025,label+"Thumb",arm,pearl,16)
      cylinder(label+"_Index_Geometry",(side*.78,-.04,.96),(side*.78,-.05,.87),.022,label+"Index",arm,pearl,16)
      cylinder(label+"_Middle_Geometry",(side*.84,-.04,.96),(side*.85,-.05,.87),.022,label+"Middle",arm,pearl,16)
    # Legs, knee armor and large illuminated boots
    for side,label in [(-1,"Left"),(1,"Right")]:
      uv(label+"_Thigh_Armor",(side*.23,0,.73),(.19,.22,.28),label+"UpperLeg",arm,pearl)
      uv(label+"_Knee_Joint",(side*.23,-.01,.51),(.15,.16,.14),label+"LowerLeg",arm,graphite)
      uv(label+"_Knee_Light",(side*.23,-.145,.52),(.105,.035,.11),label+"LowerLeg",arm,cyan)
      uv(label+"_Shin_Armor",(side*.23,0,.30),(.17,.19,.25),label+"LowerLeg",arm,pearl)
      uv(label+"_Boot",(side*.23,-.10,.105),(.24,.31,.15),label+"Foot",arm,pearl)
      uv(label+"_Boot_Sole",(side*.23,-.10,.015),(.245,.32,.055),label+"Foot",arm,rubber)
      cube(label+"_Boot_Light",(side*.23,-.385,.11),(.20,.025,.045),label+"Toe",arm,cyan,.02)
    return {"pearl":pearl,"graphite":graphite,"cyan":cyan,"screen":screen,"rubber":rubber}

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
