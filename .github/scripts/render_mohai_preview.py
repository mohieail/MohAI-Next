#!/usr/bin/env python3
"""Render review views of the standalone MohAI character GLB. No Android assets are touched."""
import bpy, math, os, sys
from mathutils import Vector

args = sys.argv[sys.argv.index("--")+1:] if "--" in sys.argv else []
if len(args) != 2:
    raise SystemExit("usage: blender --background --python render_mohai_preview.py -- MODEL.glb OUTPUT_DIR")
model, outdir = os.path.abspath(args[0]), os.path.abspath(args[1])
os.makedirs(outdir, exist_ok=True)
bpy.ops.wm.read_factory_settings(use_empty=True)
bpy.ops.import_scene.gltf(filepath=model)
scene = bpy.context.scene
scene.render.engine = "BLENDER_EEVEE_NEXT"
scene.eevee.taa_render_samples = 48
scene.render.resolution_x = 1200
scene.render.resolution_y = 1200
scene.render.resolution_percentage = 100
scene.render.image_settings.file_format = "PNG"
scene.render.film_transparent = False
scene.world.color = (0.035, 0.045, 0.065)
# Neutral studio floor/background.
bpy.ops.mesh.primitive_plane_add(size=200, location=(0,0,-0.015))
floor=bpy.context.object
floor.name="Preview_Studio_Floor"
mat=bpy.data.materials.new("Preview_Studio_Matte"); mat.diffuse_color=(0.055,0.07,0.095,1)
mat.use_nodes=True
mat.node_tree.nodes["Principled BSDF"].inputs["Base Color"].default_value=(0.055,0.07,0.095,1)
mat.node_tree.nodes["Principled BSDF"].inputs["Roughness"].default_value=.82
floor.data.materials.append(mat)

def area(name, loc, power, size, color, target):
    data=bpy.data.lights.new(name,"AREA"); data.energy=power; data.shape="DISK"; data.size=size; data.color=color
    obj=bpy.data.objects.new(name,data); scene.collection.objects.link(obj); obj.location=loc
    obj.rotation_euler=(Vector(target)-obj.location).to_track_quat("-Z","Y").to_euler()

target=(0,0,1.45)
area("Key_Light",(4,-5,5),950,4,(.78,.88,1),target)
area("Fill_Light",(-4,-3,3),700,3,(.35,.75,1),target)
area("Rim_Light",(1,4,4),1100,3,(.25,.85,1),target)

camdata=bpy.data.cameras.new("Review_Camera"); cam=bpy.data.objects.new("Review_Camera",camdata); scene.collection.objects.link(cam)
scene.camera=cam; camdata.type="ORTHO"; camdata.ortho_scale=3.55; camdata.lens=55
views=[
 ("front",(0,-7,1.55)),
 ("three_quarter",(5,-7,1.55)),
 ("side",(7,0,1.55)),
 ("rear",(0,7,1.55)),
]
for name,loc in views:
    cam.location=loc
    cam.rotation_euler=(Vector(target)-cam.location).to_track_quat("-Z","Y").to_euler()
    scene.render.filepath=os.path.join(outdir,"mohai_"+name+".png")
    bpy.ops.render.render(write_still=True)
    print("MOHAI_PREVIEW_RENDERED",name,scene.render.filepath)
