#!/usr/bin/env python3
"""
Generates the Flashlight item texture and pack icons.

The art is code rather than a binary blob on purpose: a 16x16 item texture is small enough that a
pixel map is more reviewable in a diff than a PNG, and regenerating is deterministic. Run:

    python3 tools/generate_textures.py

It writes the SAME PNG to both the Java and Bedrock pack trees. That is deliberate -- the two
editions must show the same art, and copying from one source removes the chance of them drifting.

Texture rules that are not negotiable (Minecraft enforces them, not us):
  * square, power-of-two dimensions. A single non-power-of-two texture in a pack degrades or
    disables mipmapping GAME-WIDE, not just for that item.
  * RGBA. The transparent background must really be alpha 0, not white.

Provenance: mirrors redstone-stuff/tools/generate_textures.py (same repo family, same license).
"""

from pathlib import Path

from PIL import Image

REPO = Path(__file__).resolve().parent.parent
JAVA_TEXTURE = REPO / "src/main/resources/pack/assets/flashlight/textures/item/flashlight.png"
BEDROCK_TEXTURE = REPO / "src/main/resources/bedrock/textures/items/flashlight.png"
JAVA_PACK_ICON = REPO / "src/main/resources/pack/pack.png"
BEDROCK_PACK_ICON = REPO / "src/main/resources/bedrock/pack_icon.png"

# Pack icons are square too; 128 is the conventional size and a power of two.
PACK_ICON_SIZE = 128
PACK_ICON_BACKGROUND = (26, 22, 18, 255)  # subtly dark, so the copper body pops
PACK_ICON_BORDER = (58, 36, 18, 255)      # faint copper-dark frame

# A copper flashlight: the barrel runs on a copper ramp -- lit highlight (H) on the upper-left
# edge, two body pixels (C), shadow (S) on the lower-right edge -- so it reads as a rounded tube
# rather than a flat bar. The muzzle at the top-right is a copper bezel ring (R) around pale lens
# glass (L) with a small emissive glint/flare (G) where the beam leaves the lens. The tail cap at
# the bottom-left is a dark copper end (D).
PALETTE = {
    ".": (0, 0, 0, 0),          # transparent
    "H": (232, 150, 96, 255),   # barrel highlight, the lit copper edge
    "C": (188, 110, 64, 255),   # barrel body, copper
    "S": (138, 74, 42, 255),    # barrel shadow edge
    "D": (86, 44, 26, 255),     # tail cap, dark copper
    "R": (150, 86, 50, 255),    # lens bezel ring
    "L": (198, 230, 240, 255),  # lens glass
    "G": (255, 248, 214, 255),  # emissive lens glint / flare
}

# 16x16, a flashlight held on the diagonal like a tool: the copper barrel is a solid four-wide
# band that steps one column per row from the lit muzzle at the top-right down to the dark tail
# cap at the bottom-left, with the emissive lens flare in the top-right corner.
FLASHLIGHT = [
    "............LGG.",
    "...........RRLGG",
    "..........HRCLL.",
    ".........HCCS...",
    "........HCCS....",
    ".......HCCS.....",
    "......HCCS......",
    ".....HCCS.......",
    "....HCCS........",
    "...HCCS.........",
    "..HCCS..........",
    ".HCCS...........",
    "DCCS............",
    "DDS.............",
    "................",
    "................",
]


def render(rows, palette):
    size = len(rows)
    if any(len(row) != size for row in rows):
        raise ValueError("texture must be square")
    if size & (size - 1):
        raise ValueError(f"texture side {size} is not a power of two")

    image = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    pixels = image.load()
    for y, row in enumerate(rows):
        for x, key in enumerate(row):
            if key not in palette:
                raise KeyError(f"row {y} column {x} uses undefined palette key {key!r}")
            pixels[x, y] = palette[key]
    return image


def render_pack_icon(flashlight):
    """The flashlight art scaled up with nearest-neighbour on a subtly dark framed background.

    Nearest-neighbour only: any smoothing filter would blur the pixel art. The flashlight is
    scaled by an integer factor (16 -> 112, x7) and centered, so every source pixel maps to a
    crisp 7x7 block.
    """
    if PACK_ICON_SIZE & (PACK_ICON_SIZE - 1):
        raise ValueError(f"pack icon side {PACK_ICON_SIZE} is not a power of two")

    icon = Image.new("RGBA", (PACK_ICON_SIZE, PACK_ICON_SIZE), PACK_ICON_BACKGROUND)
    pixels = icon.load()
    border = 2
    for y in range(PACK_ICON_SIZE):
        for x in range(PACK_ICON_SIZE):
            if x < border or y < border or x >= PACK_ICON_SIZE - border or y >= PACK_ICON_SIZE - border:
                pixels[x, y] = PACK_ICON_BORDER

    scale = (PACK_ICON_SIZE - 16) // flashlight.width  # x7: integer scale, 8px margin all round
    scaled = flashlight.resize((flashlight.width * scale, flashlight.height * scale), Image.NEAREST)
    offset = (PACK_ICON_SIZE - scaled.width) // 2
    icon.paste(scaled, (offset, offset), scaled)
    return icon


def main():
    image = render(FLASHLIGHT, PALETTE)
    for target in (JAVA_TEXTURE, BEDROCK_TEXTURE):
        target.parent.mkdir(parents=True, exist_ok=True)
        image.save(target, "PNG", optimize=True)
        print(f"wrote {target.relative_to(REPO)} ({image.width}x{image.height})")

    icon = render_pack_icon(image)
    for target in (JAVA_PACK_ICON, BEDROCK_PACK_ICON):
        target.parent.mkdir(parents=True, exist_ok=True)
        icon.save(target, "PNG", optimize=True)
        print(f"wrote {target.relative_to(REPO)} ({icon.width}x{icon.height})")

    preview = image.resize((image.width * 24, image.height * 24), Image.NEAREST)
    preview_path = REPO / "target" / "flashlight_preview.png"
    preview_path.parent.mkdir(parents=True, exist_ok=True)
    preview.save(preview_path, "PNG")
    print(f"wrote {preview_path.relative_to(REPO)} (preview only, not shipped)")


if __name__ == "__main__":
    main()
