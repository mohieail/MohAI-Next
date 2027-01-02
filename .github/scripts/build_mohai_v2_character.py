#!/usr/bin/env python3
"""Build the official MohAI v2 humanoid mascot and its independent animation rig.

Review-only generation is performed by mohai-character-preview.yml; the exported file
must remain outside app/src/main/assets until explicit owner approval.
The standalone preview workflow renders four review views before any app integration.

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
    """Build the approved articulated humanoid MohAI character.

    Front is -Y; rear is +Y. Front and rear torso displays are independent.
    """
    pearl = material("Pearl_White_Ceramic", (.84,.90,.97), .42, .22)
    white = material("Pearl_Highlight", (.96,.98,1.0), .28, .18)
    graphite = material("Graphite_Joints", (.012,.025,.043), .72, .22)
    cyan = material("MohAI_Turquoise_Emission", (.0,.66,.82), .20, .16, (.0,.85,1.0))
    cyan_dark = material("Turquoise_Enamel", (.0,.25,.34), .42, .20)
    screen = material("Face_Black_Glass", (.001,.006,.018), .48, .07)
    gold = material("Warm_Metal_Accent", (.42,.25,.10), .72, .22)

    # Torso: separate armored chest, abdomen and pelvis pieces.
    cube("Torso_Main_Chest_Armor", (0,0,1.56), (.82,.52,.62), "Chest", arm, pearl, .22)
    cube("Torso_Abdomen_Armor", (0,0,1.22), (.66,.46,.48), "Spine", arm, white, .19)
    cube("Pelvis_Armor", (0,0,1.00), (.68,.48,.34), "Hips", arm, pearl, .15)
    uv("Neck_Actuator", (0,0,1.91), (.16,.16,.13), "Neck", arm, graphite)
    cylinder("Neck_Cyan_Accent", (0,-.01,1.86), (0,-.01,1.91), .13, "Neck", arm, cyan_dark)

    # Head shell, dark face glass, turquoise eyes and side audio modules.
    cube("Head_Shell", (0,0,2.27), (.94,.72,.76), "Head", arm, pearl, .27)
    cube("Face_Display_Bezel", (0,-.365,2.27), (.79,.085,.57), "Head", arm, graphite, .25)
    cube("Face_Display_Turquoise_Rim", (0,-.414,2.27), (.755,.035,.535), "Head", arm, cyan_dark, .235)
    cube("Face_Display", (0,-.438,2.27), (.715,.035,.495), "Head", arm, screen, .22)
    cube("Face_Display_Glass_Inner", (0,-.458,2.27), (.685,.018,.465), "Head", arm, screen, .20)
    for x, side in [(-.17,"L"),(.17,"R")]:
        uv("Eye_Glow_"+side, (x,-.423,2.30), (.105,.018,.105), "Head", arm, cyan, 32, 20)
        uv("Eye_Pupil_"+side, (x,-.440,2.30), (.052,.012,.060), "Head", arm, graphite, 24, 16)
        uv("Eye_Highlight_"+side, (x-.025,-.452,2.335), (.018,.008,.018), "Head", arm, white, 16, 12)
        uv("Cheek_Light_"+side, (x*1.48,-.414,2.19), (.045,.012,.018), "Head", arm, cyan)
        uv("Audio_Module_"+side, (x*2.52,0,2.27), (.115,.17,.19), "Head", arm, graphite)
        uv("Audio_Module_Outer_"+side, (x*2.58,-.015,2.27), (.095,.15,.16), "Head", arm, gold)
        uv("Audio_Module_Cyan_"+side, (x*2.64,-.02,2.27), (.065,.11,.12), "Head", arm, cyan_dark)

    # Smile curve built as a small turquoise mesh-like capsule sequence.
    uv("Smile_Left", (-.055,-.426,2.16), (.045,.012,.012), "Head", arm, cyan)
    uv("Smile_Center", (0,-.430,2.145), (.060,.012,.012), "Head", arm, cyan)
    uv("Smile_Right", (.055,-.426,2.16), (.045,.012,.012), "Head", arm, cyan)

    # Antenna and halo.
    cylinder("Antenna_Stem", (0,0,2.64), (0,0,2.83), .025, "Head", arm, gold, 24)
    uv("Antenna_Lamp_Core", (0,0,2.88), (.075,.075,.075), "Head", arm, cyan)
    torus("Antenna_Lamp_Rim", (0,0,2.88), .09, .012, "Head", arm, cyan, rotation=(0,0,0))
    torus("Antenna_Halo", (0,0,2.76), .13, .012, "Head", arm, cyan, rotation=(0,0,0))

    # Circular chest reactor stays separate from both identity displays.
    uv("Chest_Core_Housing", (0,-.285,1.68), (.19,.045,.19), "Chest", arm, graphite)
    torus("Chest_Core_Ring", (0,-.326,1.68), .145, .025, "Chest", arm, gold, rotation=(math.pi/2,0,0))
    uv("Chest_Core_Light", (0,-.340,1.68), (.105,.022,.105), "Chest", arm, cyan)

    # Front display below chest reactor.
    cube("Abdomen_Display_Frame", (0,-.267,1.385), (.43,.065,.355), "Chest", arm, graphite, .055)
    cube("Abdomen_Display_Rim", (0,-.307,1.385), (.395,.028,.325), "Chest", arm, cyan_dark, .048)
    cube("Abdomen_Display_Glass", (0,-.326,1.385), (.365,.018,.295), "Chest", arm, screen, .042)
    def display_text(name, text_value, location, rotation, bone, size):
        curve=bpy.data.curves.new(name+"_Curve","FONT")
        curve.body=text_value; curve.size=size; curve.align_x="CENTER"; curve.align_y="CENTER"; curve.extrude=.001
        obj=bpy.data.objects.new(name,curve); bpy.context.collection.objects.link(obj)
        obj.location=location; obj.rotation_euler=rotation
        bpy.ops.object.select_all(action="DESELECT")
        bpy.context.view_layer.objects.active=obj; obj.select_set(True)
        bpy.ops.object.convert(target="MESH"); obj=bpy.context.object; obj.name=name
        obj.parent=arm; obj.parent_type="BONE"; obj.parent_bone=bone
        obj.data.materials.append(cyan)
        for poly in obj.data.polygons: poly.use_smooth=True
        return obj
    display_text("MohAI_Abdomen_Display_Text","Moh Ai",(0,-.339,1.435),(math.pi/2,0,0),"Chest",.095)
    # Rear display is a separate screen, facing +Y, and must remain visible.
    cube("Back_Display_Frame", (0,.267,1.48), (.41,.065,.335), "Chest", arm, graphite, .055)
    cube("Back_Display_Rim", (0,.307,1.48), (.375,.028,.305), "Chest", arm, cyan_dark, .048)
    cube("Back_Display_Glass", (0,.326,1.48), (.345,.018,.275), "Chest", arm, screen, .042)
    # Rear text normal must face +Y; do not rotate it back toward the torso.
    display_text("MohAI_Back_Display_Text","Moh Ai",(0,.339,1.495),(-math.pi/2,0,0),"Chest",.090)
    for x in (-.09,0,.09):
        uv("Back_Display_Status_"+str(x), (x,.316,1.425), (.018,.008,.018), "Chest", arm, cyan, 16, 10)

    # Articulated arms: shoulder caps, upper arms, elbow joints, forearms,
    # wrists, palms, thumbs and three visible fingers on each hand.
    for side,label in [(-1,"Left"),(1,"Right")]:
        uv(label+"_Shoulder_Joint",(side*.43,0,1.76),(.16,.17,.17),label+"Shoulder",arm,graphite)
        uv(label+"_Shoulder_Armor",(side*.48,-.015,1.76),(.19,.205,.20),label+"Shoulder",arm,pearl)
        torus(label+"_Shoulder_Cyan_Ring",(side*.49,-.02,1.76),.125,.018,label+"Shoulder",arm,cyan,rotation=(0,math.pi/2,0))
        cylinder(label+"_UpperArm_Core",(side*.53,0,1.69),(side*.68,0,1.43),.105,label+"UpperArm",arm,graphite)
        uv(label+"_UpperArm_Armor",(side*.60,-.01,1.56),(.14,.15,.22),label+"UpperArm",arm,white)
        uv(label+"_Elbow_Joint",(side*.69,0,1.40),(.105,.12,.11),label+"Forearm",arm,graphite)
        cylinder(label+"_Forearm_Core",(side*.70,0,1.38),(side*.77,0,1.10),.085,label+"Forearm",arm,graphite)
        uv(label+"_Forearm_Armor",(side*.74,-.012,1.24),(.13,.145,.22),label+"Forearm",arm,pearl)
        torus(label+"_Wrist_Ring",(side*.77,-.01,1.09),.085,.018,label+"Hand",arm,cyan,rotation=(0,math.pi/2,0))
        uv(label+"_Palm",(side*.79,-.015,1.00),(.105,.09,.13),label+"Hand",arm,white)
        uv(label+"_Thumb",(side*.70,-.045,.98),(.045,.055,.085),label+"Thumb",arm,graphite)
        for idx,offset in enumerate((-.055,0,.055)):
            uv(label+"_Finger_"+str(idx+1),(side*(.80+offset),-.045,.88),(.032,.045,.09),label+("Index" if idx==0 else "Middle"),arm,graphite,20,14)

    # Legs with hip joints, thigh armor, knee caps, shins, ankles and boots.
    for side,label in [(-1,"Left"),(1,"Right")]:
        uv(label+"_Hip_Joint",(side*.22,0,.99),(.16,.17,.16),"Hips",arm,graphite)
        uv(label+"_Thigh_Armor",(side*.23,-.005,.77),(.18,.19,.28),label+"UpperLeg",arm,pearl)
        cylinder(label+"_Thigh_Core",(side*.23,0,.91),(side*.23,0,.57),.105,label+"UpperLeg",arm,graphite)
        uv(label+"_Knee_Joint",(side*.23,-.005,.53),(.125,.14,.13),label+"LowerLeg",arm,graphite)
        uv(label+"_Knee_Armor",(side*.23,-.115,.54),(.13,.055,.15),label+"LowerLeg",arm,white)
        uv(label+"_Shin_Armor",(side*.23,-.005,.34),(.15,.17,.23),label+"LowerLeg",arm,pearl)
        cylinder(label+"_Shin_Core",(side*.23,0,.48),(side*.23,0,.19),.085,label+"LowerLeg",arm,graphite)
        uv(label+"_Ankle_Joint",(side*.23,0,.17),(.095,.10,.09),label+"Ankle",arm,graphite)
        uv(label+"_Boot",(side*.23,-.115,.105),(.18,.30,.12),label+"Foot",arm,white)
        uv(label+"_Boot_Sole",(side*.23,-.13,.035),(.19,.30,.045),label+"Foot",arm,graphite)
        torus(label+"_Boot_Cyan_Trim",(side*.23,-.32,.10),.075,.014,label+"Foot",arm,cyan,rotation=(math.pi/2,0,0))
        uv(label+"_Toe_Cap",(side*.23,-.34,.12),(.12,.08,.06),label+"Toe",arm,pearl)

    # Distinct mechanical joint collars and cyan details.
    for side,label in [(-1,"Left"),(1,"Right")]:
        for name,loc,bone in [
            ("Elbow",(side*.70,0,1.40),label+"Forearm"),
            ("Knee",(side*.23,0,.53),label+"LowerLeg"),
        ]:
            torus(label+"_"+name+"_Joint_Collar",loc,.105,.018,bone,arm,gold,rotation=(0,math.pi/2,0))

    # Wearable accessory meshes remain separate selectable objects.
    outfit_specs=[("Formal",(.12,.19,.31),(.90,.72,.60)),("Sport",(.04,.30,.42),(.75,.92,.80)),("Casual",(.20,.12,.08),(.88,.78,.66)),("Space",(.08,.24,.36),(.78,.86,.98))]
    for variant,tint,highlight in outfit_specs:
        outer=material("Accessory_"+variant+"_Fabric",tint,.18,.42)
        trim=material("Accessory_"+variant+"_Trim",highlight,.28,.30)
        uv("Accessory_Outfit_"+variant+"_Chest",(0,-.18,1.56),(.30,.025,.19),"Chest",arm,outer,32,20)
        for side,label in [(-1,"L"),(1,"R")]:
            uv("Accessory_Outfit_"+variant+"_Shoulder_"+label,(side*.48,-.02,1.76),(.20,.20,.19),("Left" if side<0 else "Right")+"Shoulder",arm,trim,24,16)
    hat_white=material("Accessory_Hat_White",(.82,.88,.96),.35,.25)
    hat_dark=material("Accessory_Hat_Dark",(.025,.07,.12),.45,.28)
    hat_cyan=material("Accessory_Hat_Cyan",(.0,.45,.58),.30,.22,(.0,.5,.7))
    uv("Accessory_Hat_Sport_Crown",(0,0,2.64),(.30,.27,.10),"Head",arm,hat_cyan)
    cube("Accessory_Hat_Sport_Visor",(0,-.20,2.61),(.42,.20,.035),"Head",arm,hat_dark,.025)
    cylinder("Accessory_Hat_Formal_Crown",(0,0,2.62),(0,0,2.76),.22,"Head",arm,hat_dark,36)
    cylinder("Accessory_Hat_Formal_Brim",(0,0,2.61),(0,0,2.64),.30,"Head",arm,hat_white,36)
    uv("Accessory_Hat_Space_Dome",(0,0,2.65),(.40,.36,.16),"Head",arm,hat_white)
    torus("Accessory_Hat_Space_Rim",(0,0,2.61),.36,.025,"Head",arm,hat_cyan,rotation=(0,0,0))
    shoe_sport=material("Accessory_Shoe_Sport",(.02,.12,.19),.35,.30)
    shoe_classic=material("Accessory_Shoe_Classic",(.16,.08,.035),.38,.30)
    shoe_light=material("Accessory_Shoe_Light",(.0,.52,.66),.25,.20,(.0,.8,1.0))
    for side,label in [(-1,"L"),(1,"R")]:
        uv("Accessory_Shoes_Sport_"+label,(side*.23,-.12,.105),(.18,.30,.12),"LeftFoot" if side<0 else "RightFoot",arm,shoe_sport)
        uv("Accessory_Shoes_Classic_"+label,(side*.23,-.12,.105),(.18,.30,.12),"LeftFoot" if side<0 else "RightFoot",arm,shoe_classic)
        uv("Accessory_Shoes_Light_"+label,(side*.23,-.12,.105),(.18,.30,.12),"LeftFoot" if side<0 else "RightFoot",arm,shoe_light)
    return {"pearl":pearl,"graphite":graphite,"cyan":cyan,"screen":screen}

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
