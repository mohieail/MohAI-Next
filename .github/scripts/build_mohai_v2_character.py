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
    # The approved reference is a compact, armored white-and-turquoise companion:
    # broad rounded rectangular head, glossy black visor, cyan eye rings, antenna,
    # layered shoulder/limb armor, chest core, and a lit rear power module.
    pearl=material("Pearl_White_Ceramic",(.78,.84,.94),.42,.23)
    pearl_light=material("Pearl_Highlight",(.91,.94,1.0),.32,.2)
    graphite=material("Graphite_Joints",(.012,.025,.043),.76,.22)
    cyan=material("MohAI_Turquoise_Emission",(.0,.66,.82),.22,.17,(.0,.85,1.0))
    cyan_dark=material("Turquoise_Enamel",(.0,.28,.38),.48,.2)
    screen=material("Face_Black_Glass",(.002,.008,.021),.45,.08)
    rubber=material("Sole_Rubber",(.009,.018,.03),.25,.42)

    # Torso: a broad curved armor shell, distinct shoulder collar and articulated waist.
    cube("Torso_Armored_Carapace",(0,0,1.56),(.88,.52,.64),"Chest",arm,pearl,.22)
    cube("Chest_Inner_Bib",(0,-.275,1.57),(.68,.08,.51),"Chest",arm,pearl_light,.14)
    uv("Neck_Actuator",(0,0,1.93),(.20,.20,.16),"Neck",arm,graphite)
    torus("Neck_Collar",(0,0,1.94),.19,.035,"Neck",arm,cyan_dark)
    uv("Abdomen_Actuator",(0,0,1.17),(.30,.27,.20),"Spine",arm,graphite)
    cube("Waist_Armor",(0,-.015,1.13),(.63,.43,.22),"Spine",arm,pearl,.09)
    uv("Pelvis_Armor",(0,0,.96),(.36,.29,.20),"Hips",arm,pearl)

    # Distinctive chest reactor and subtle diagonal turquoise armor inlays.
    uv("Chest_Core_Housing",(0,-.337,1.66),(.19,.045,.19),"Chest",arm,graphite)
    torus("Chest_Core_Ring",(0,-.377,1.66),.137,.026,"Chest",arm,cyan)
    uv("Chest_Core_Light",(0,-.382,1.66),(.105,.025,.105),"Chest",arm,cyan)
    for side,label in [(-1,"L"),(1,"R")]:
        stripe=cube("Chest_Turquoise_Inlay_"+label,(side*.31,-.327,1.65),(.065,.025,.30),"Chest",arm,cyan_dark,.025)
        stripe.rotation_euler[1]=side*math.radians(-13)
        uv("Chest_Accent_Lamp_"+label,(side*.34,-.35,1.48),(.035,.018,.055),"Chest",arm,cyan,20,12)
    # Permanent MohAI identity display integrated into the lower abdomen.
    # The dark glass panel is framed by pearl ceramic and a turquoise illuminated rim.
    display_frame = cube(
        "Abdomen_Display_Frame", (0,-.326,1.365), (.405,.075,.235),
        "Spine", arm, graphite, .055
    )
    display_rim = cube(
        "Abdomen_Display_Rim", (0,-.369,1.365), (.365,.035,.195),
        "Spine", arm, cyan_dark, .045
    )
    display_glass = cube(
        "Abdomen_Display_Glass", (0,-.391,1.365), (.325,.018,.155),
        "Spine", arm, screen, .032
    )
    # Export the wordmark as mesh geometry so it remains visible in glTF/Filament.
    display_text_curve = bpy.data.curves.new("MohAI_Abdomen_Display_Text", "FONT")
    display_text_curve.body = "Moh AI"
    display_text_curve.size = .082
    display_text_curve.align_x = "CENTER"
    display_text_curve.align_y = "CENTER"
    display_text_curve.extrude = .001
    display_text = bpy.data.objects.new("MohAI_Abdomen_Display_Text", display_text_curve)
    bpy.context.collection.objects.link(display_text)
    display_text.location = (0,-.404,1.365)
    display_text.rotation_euler = (math.pi/2,0,0)
    bpy.context.view_layer.objects.active = display_text
    display_text.select_set(True)
    bpy.ops.object.convert(target="MESH")
    display_text = bpy.context.object
    display_text.name = "MohAI_Abdomen_Display_Text"
    display_text.parent = arm
    display_text.parent_type = "BONE"
    display_text.parent_bone = "Spine"
    display_text.data.materials.append(cyan)
    for polygon in display_text.data.polygons:
        polygon.use_smooth = True

    # Wide, softly squared helmet shell and large black glass facial display.
    cube("Head_Shell",(0,0,2.22),(1.04,.78,.82),"Head",arm,pearl,.25)
    cube("Head_Front_Bezel",(0,-.386,2.22),(.91,.075,.65),"Head",arm,pearl_light,.20)
    cube("Face_Display",(0,-.432,2.22),(.82,.055,.55),"Head",arm,screen,.17)
    for x,side in [(-.205,"L"),(.205,"R")]:
        torus("Eye_Turquoise_Ring_"+side,(x,-.472,2.26),.104,.026,"Head",arm,cyan)
        uv("Eye_Inner_Glass_"+side,(x,-.469,2.26),(.071,.018,.078),"Head",arm,cyan_dark,32,20)
        uv("Eye_Pupil_"+side,(x,-.49,2.26),(.039,.012,.047),"Head",arm,screen,24,16)
        uv("Eye_Glint_"+side,(x-.016,-.506,2.282),(.018,.009,.020),"Head",arm,pearl_light,16,12)
        brow=uv("Eyebrow_"+side,(x,-.47,2.405),(.105,.018,.018),"Head",arm,cyan,24,12)
        brow.rotation_euler[1]=(1 if side == "L" else -1)*math.radians(5)
    uv("Smile",(0,-.477,2.055),(.115,.018,.038),"Jaw",arm,cyan,24,16)
    uv("Mouth_Inner",(0,-.491,2.057),(.070,.012,.018),"Jaw",arm,screen,24,12)

    # Turquoise crown plate, articulated dark antenna and luminous spherical tip.
    cube("Crown_Graphite_Base",(0,-.015,2.635),(.56,.30,.075),"Head",arm,graphite,.055)
    cube("Crown_Turquoise_Plate",(0,-.035,2.675),(.48,.25,.055),"Head",arm,cyan_dark,.045)
    cube("Crown_Light_Inlay",(0,-.17,2.682),(.25,.025,.018),"Head",arm,cyan,.008)
    cylinder("Antenna_Stem",(0,0,2.66),(0,0,2.91),.032,"Head",arm,graphite,24)
    uv("Antenna_Lamp_Core",(0,0,2.96),(.065,.065,.065),"Head",arm,cyan,32,20)
    torus("Antenna_Lamp_Rim",(0,0,2.96),.073,.012,"Head",arm,pearl_light,rotation=(0,0,0))
    uv("Antenna_Base",(0,0,2.64),(.105,.10,.055),"Head",arm,graphite)

    # Large side audio pucks with bright cyan inner discs and white outer rings.
    for side,label in [(-1,"L"),(1,"R")]:
        cylinder("Ear_Puck_Graphite_"+label,(side*.49,0,2.20),(side*.58,0,2.20),.19,"Head",arm,graphite,40)
        cylinder("Ear_Puck_Pearl_Rim_"+label,(side*.575,0,2.20),(side*.62,0,2.20),.158,"Head",arm,pearl_light,40)
        cylinder("Ear_Puck_Cyan_Core_"+label,(side*.62,0,2.20),(side*.645,0,2.20),.115,"Head",arm,cyan_dark,40)
        cylinder("Ear_Puck_Light_"+label,(side*.645,0,2.20),(side*.66,0,2.20),.078,"Head",arm,cyan,40)

    # Rear power module: visible on the back view of the official character.
    cube("Back_Power_Module_Frame",(0,.285,1.57),(.46,.085,.48),"Chest",arm,graphite,.09)
    cube("Back_Power_Module_Enamel",(0,.336,1.57),(.35,.035,.38),"Chest",arm,cyan_dark,.06)
    cube("Back_Power_Core",(0,.359,1.57),(.075,.018,.28),"Chest",arm,cyan,.025)
    for side in [-1,1]:
        uv("Back_Power_Indicator_"+str(side),(side*.115,.36,1.57),(.025,.015,.12),"Chest",arm,cyan,20,12)

    # Shoulder caps sit over dark ball-joints; the forearms and hands are visibly segmented.
    for side,label in [(-1,"Left"),(1,"Right")]:
        uv(label+"_Shoulder_Joint",(side*.48,0,1.78),(.17,.20,.17),label+"Shoulder",arm,graphite)
        cube(label+"_Shoulder_Armor",(side*.49,-.015,1.80),(.33,.40,.27),label+"Shoulder",arm,pearl,.13)
        uv(label+"_Shoulder_Cyan_Pip",(side*.54,-.235,1.80),(.07,.025,.09),label+"Shoulder",arm,cyan,24,16)
        cylinder(label+"_UpperArm_Core",(side*.62,0,1.66),(side*.72,0,1.42),.095,label+"UpperArm",arm,graphite,28)
        uv(label+"_UpperArm_Armor",(side*.67,-.025,1.55),(.135,.17,.23),label+"UpperArm",arm,pearl,32,20)
        uv(label+"_Elbow_Joint",(side*.72,0,1.40),(.12,.13,.12),label+"Forearm",arm,graphite)
        uv(label+"_Forearm_Armor",(side*.755,-.015,1.23),(.15,.17,.25),label+"Forearm",arm,pearl_light,32,20)
        uv(label+"_Forearm_Turquoise_Inlay",(side*.82,-.145,1.23),(.045,.025,.13),label+"Forearm",arm,cyan,24,16)
        torus(label+"_Wrist_Ring",(side*.78,0,1.08),.09,.022,label+"Hand",arm,cyan_dark,rotation=(0,math.pi/2,0))
        uv(label+"_Palm",(side*.80,-.025,.99),(.12,.12,.14),label+"Hand",arm,graphite)
        uv(label+"_Hand_Backplate",(side*.80,-.105,1.00),(.09,.025,.075),label+"Hand",arm,pearl)
        cylinder(label+"_Thumb_Geometry",(side*.72,-.04,1.00),(side*.68,-.05,.91),.027,label+"Thumb",arm,pearl_light,16)
        cylinder(label+"_Index_Geometry",(side*.78,-.04,.96),(side*.78,-.05,.87),.023,label+"Index",arm,pearl_light,16)
        cylinder(label+"_Middle_Geometry",(side*.84,-.04,.96),(side*.85,-.05,.87),.023,label+"Middle",arm,pearl_light,16)
        uv(label+"_Finger_Tip_1",(side*.78,-.05,.865),(.024,.024,.026),label+"Index",arm,graphite,16,12)
        uv(label+"_Finger_Tip_2",(side*.85,-.05,.865),(.024,.024,.026),label+"Middle",arm,graphite,16,12)

    # Armored thighs, glowing turquoise kneepads, shin guards and broad boots.
    for side,label in [(-1,"Left"),(1,"Right")]:
        uv(label+"_Hip_Joint",(side*.23,0,.91),(.15,.17,.14),label+"UpperLeg",arm,graphite)
        uv(label+"_Thigh_Armor",(side*.23,-.01,.73),(.19,.23,.28),label+"UpperLeg",arm,pearl_light)
        uv(label+"_Knee_Joint",(side*.23,-.015,.51),(.145,.16,.13),label+"LowerLeg",arm,graphite)
        cube(label+"_Knee_Plate",(side*.23,-.155,.52),(.245,.085,.25),label+"LowerLeg",arm,cyan_dark,.09)
        cube(label+"_Knee_Light",(side*.23,-.207,.52),(.145,.025,.17),label+"LowerLeg",arm,cyan,.055)
        uv(label+"_Shin_Armor",(side*.23,0,.30),(.175,.205,.25),label+"LowerLeg",arm,pearl)
        uv(label+"_Shin_Side_Light",(side*.385,-.045,.30),(.035,.045,.105),label+"LowerLeg",arm,cyan,24,16)
        torus(label+"_Ankle_Ring",(side*.23,0,.16),.13,.028,label+"Ankle",arm,graphite)
        uv(label+"_Boot_Upper",(side*.23,-.105,.105),(.245,.32,.155),label+"Foot",arm,pearl_light)
        uv(label+"_Boot_Sole",(side*.23,-.105,.018),(.25,.33,.055),label+"Foot",arm,rubber)
        cube(label+"_Boot_Toe_Light",(side*.23,-.402,.115),(.205,.028,.045),label+"Toe",arm,cyan,.02)
        uv(label+"_Boot_Side_Light",(side*.405,-.14,.12),(.028,.075,.045),label+"Foot",arm,cyan,20,12)

    # Real wearable meshes. Each variant is a separate named GLB node so the
    # Android renderer can toggle it independently without replacing the mascot.
    # Outfit shells are attached to Chest; hats to Head; shoe overlays to Foot.
    outfit_specs = [
      ("Formal", (0.12,0.19,0.31), (.90,.72,.60)),
      ("Sport", (0.04,0.30,0.42), (.75,.92,.80)),
      ("Casual", (0.20,0.12,0.08), (.88,.78,.66)),
      ("Space", (0.08,0.24,0.36), (.78,.86,.98)),
    ]
    for variant, tint, highlight in outfit_specs:
      outer=material("Accessory_"+variant+"_Fabric",tint,.18,.48)
      trim=material("Accessory_"+variant+"_Trim",highlight,.28,.34)
      cube("Accessory_Outfit_"+variant+"_Torso",(0,-.305,1.57),(.76,.105,.49),"Chest",arm,outer,.13)
      cube("Accessory_Outfit_"+variant+"_ChestTrim",(0,-.366,1.57),(.66,.025,.075),"Chest",arm,trim,.025)
      for side,label in [(-1,"L"),(1,"R")]:
        cube("Accessory_Outfit_"+variant+"_Shoulder_"+label,(side*.49,-.02,1.80),(.36,.43,.29),"Chest",arm,outer,.12)
    # Distinct hat silhouettes, each built as a wearable mesh on the head bone.
    hat_white=material("Accessory_Hat_White",(.82,.88,.96),.35,.25)
    hat_dark=material("Accessory_Hat_Dark",(.025,.07,.12),.45,.28)
    hat_cyan=material("Accessory_Hat_Cyan",(.0,.45,.58),.30,.22,(.0,.5,.7))
    # Sports cap: crown + forward visor.
    uv("Accessory_Hat_Sport_Crown",(0,-.01,2.70),(.31,.27,.13),"Head",arm,hat_cyan)
    cube("Accessory_Hat_Sport_Visor",(0,-.255,2.665),(.48,.24,.045),"Head",arm,hat_dark,.035)
    # Formal cap: low cylindrical crown and narrow brim.
    cylinder("Accessory_Hat_Formal_Crown",(0,0,2.65),(0,0,2.79),.27,"Head",arm,hat_dark,40)
    cylinder("Accessory_Hat_Formal_Brim",(0,0,2.655),(0,0,2.68),.34,"Head",arm,hat_white,40)
    # Space helmet: outer transparent-look ring and crown dome.
    uv("Accessory_Hat_Space_Dome",(0,0,2.69),(.48,.43,.20),"Head",arm,hat_white)
    torus("Accessory_Hat_Space_Rim",(0,-.01,2.63),.43,.035,"Head",arm,hat_cyan,rotation=(0,0,0))
    # Shoe styles wrap the original boots with independent toe/sole geometry.
    shoe_sport=material("Accessory_Shoe_Sport",(.02,.12,.19),.35,.3)
    shoe_classic=material("Accessory_Shoe_Classic",(.16,.08,.035),.38,.3)
    shoe_light=material("Accessory_Shoe_Light",(.0,.52,.66),.25,.2,(.0,.8,1.0))
    for side,label in [(-1,"L"),(1,"R")]:
      uv("Accessory_Shoes_Sport_"+label,(side*.23,-.19,.13),(.255,.30,.13),"LeftFoot" if side<0 else "RightFoot",arm,shoe_sport)
      uv("Accessory_Shoes_Classic_"+label,(side*.23,-.17,.12),(.25,.29,.12),"LeftFoot" if side<0 else "RightFoot",arm,shoe_classic)
      uv("Accessory_Shoes_Light_"+label,(side*.23,-.18,.14),(.26,.31,.14),"LeftFoot" if side<0 else "RightFoot",arm,shoe_light)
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
