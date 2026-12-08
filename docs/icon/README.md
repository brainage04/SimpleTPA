# SimpleTPA icon

## The icon

`docs/icon/icon.png` is the current icon. Its SHA-256 is `5b6882552eb49275a931d6267404fb55b7573487efc5023cf1f5dfca0ee2ff3d`.

## Making the icon

The icon is a deterministic Pillow rescale of the shipped capture crop. Its regeneration reads only native_scale.py and capture-crop.png. The committed output scene or metadata is kept when the render writes one. Files for rejected candidates, earlier icons, capture harnesses, verification runs and duplicate round-3 copies were removed because this render does not read them.

## Regenerating

```sh
cd docs/icon/provenance && python3 native_scale.py
```

Compare the regenerated pixels with the committed icon. Blender renders in this repository were run headless on CPU.
