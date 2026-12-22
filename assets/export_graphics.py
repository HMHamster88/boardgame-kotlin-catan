"""Export Catan 3D hex models from Blender to front/src/assets/graphics.glb.

Usage (from the catan project root):
    blender --background --factory-startup assets/graphics.blend --python assets/export_graphics.py

Or open graphics.blend in Blender, open this file in the Text Editor and Run Script.

Only the roots listed in EXPORT_ROOTS and their children are exported.
Preview-only objects (Token_Preview), lights, the camera and the backdrop stay out
of the GLB. Root custom properties (token_radius, token_clear_radius, ...) are
kept as glTF extras so the game can read them later.
"""

from pathlib import Path
import bpy

EXPORT_ROOTS = (
    "ForestHex_Root",
    "MountainHex_Root",
    "ClayHex_Root",
    "PastureHex_Root",
    "FieldsHex_Root",
    "DesertHex_Root",
    "HarborBase_Root",
    "HarborAddon_Wood_Root",
    "HarborAddon_Clay_Root",
    "HarborAddon_Wool_Root",
    "HarborAddon_Grain_Root",
    "HarborAddon_Ore_Root",
    "HarborAddon_Three_Root",
    "Settlement_Root",
    "City_Root",
    "Road_Root",
)
OUTPUT_FILENAME = "graphics.glb"
OUTPUT_RELATIVE_PARTS = ("front", "src", "assets")


def project_dir() -> Path:
    if bpy.data.filepath:
        blend_dir = Path(bpy.data.filepath).resolve().parent
        if (blend_dir / "front" / "src" / "assets").is_dir():
            return blend_dir
        if (blend_dir.parent / "front" / "src" / "assets").is_dir():
            return blend_dir.parent
    script_path = globals().get("__file__")
    if script_path:
        return Path(script_path).resolve().parent.parent
    return Path.cwd()


def output_path() -> Path:
    return project_dir().joinpath(*OUTPUT_RELATIVE_PARTS, OUTPUT_FILENAME)


def collect_tree(root: bpy.types.Object) -> list[bpy.types.Object]:
    objects = [root]
    for child in root.children:
        objects.extend(collect_tree(child))
    return objects


def export_models() -> None:
    roots = []
    missing = []
    for name in EXPORT_ROOTS:
        root = bpy.data.objects.get(name)
        if root is None:
            missing.append(name)
        else:
            roots.append(root)
    if missing:
        raise RuntimeError(
            "Missing export root(s): " + ", ".join(missing) +
            ". Open catan/assets/graphics.blend before running this script."
        )

    if bpy.context.object is not None and bpy.context.object.mode != 'OBJECT':
        bpy.ops.object.mode_set(mode='OBJECT')

    previous_selection = list(bpy.context.selected_objects)
    previous_active = bpy.context.view_layer.objects.active
    path = output_path()
    path.parent.mkdir(parents=True, exist_ok=True)

    selected: list[bpy.types.Object] = []
    bpy.ops.object.select_all(action='DESELECT')
    for root in roots:
        for obj in collect_tree(root):
            obj.select_set(True)
            selected.append(obj)
    bpy.context.view_layer.objects.active = roots[0]

    # Models are laid out side by side in the .blend for viewing. In the GLB each
    # root is placed at the origin so the game can place/clone it per hex.
    saved_transforms = {
        root.name: (root.location.copy(), root.rotation_euler.copy(), root.scale.copy())
        for root in roots
    }
    for root in roots:
        root.location = (0.0, 0.0, 0.0)
        root.rotation_euler = (0.0, 0.0, 0.0)
        root.scale = (1.0, 1.0, 1.0)
    bpy.context.view_layer.update()

    try:
        result = bpy.ops.export_scene.gltf(
            filepath=str(path),
            export_format='GLB',
            use_selection=True,
            export_apply=False,
            export_yup=True,
            export_extras=True,
            export_materials='EXPORT',
            export_normals=True,
            export_texcoords=False,
            export_tangents=False,
            export_animations=False,
            export_cameras=False,
            export_lights=False,
            export_attributes=False,
        )
        if 'FINISHED' not in result:
            raise RuntimeError(f"glTF export did not finish: {result}")
    finally:
        for root in roots:
            loc, rot, scale = saved_transforms[root.name]
            root.location = loc
            root.rotation_euler = rot
            root.scale = scale
        bpy.context.view_layer.update()
        bpy.ops.object.select_all(action='DESELECT')
        for obj in previous_selection:
            if obj.name in bpy.context.view_layer.objects:
                obj.select_set(True)
        bpy.context.view_layer.objects.active = previous_active

    mesh_objects = [obj for obj in selected if obj.type == 'MESH']
    triangles = sum(sum(len(poly.vertices) - 2 for poly in obj.data.polygons) for obj in mesh_objects)
    print(
        f"[export_graphics] Exported {len(mesh_objects)} meshes "
        f"({triangles} triangles), {len(selected)} objects -> {path} "
        f"({path.stat().st_size} bytes)"
    )


if __name__ == "__main__":
    export_models()
