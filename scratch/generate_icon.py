import math
import struct
import zlib
import subprocess
import os

def create_png(width, height, get_pixel):
    raw_bytes = bytearray()
    for y in range(height):
        raw_bytes.append(0)  # filter type 0 (None)
        for x in range(width):
            r, g, b, a = get_pixel(x, y, width, height)
            raw_bytes.extend((int(r), int(g), int(b), int(a)))

    compressed = zlib.compress(bytes(raw_bytes), level=9)

    def chunk(tag, data):
        return struct.pack('>I', len(data)) + tag + data + struct.pack('>I', zlib.crc32(tag + data) & 0xffffffff)

    header = b'\x89PNG\r\n\x1a\n'
    ihdr = chunk(b'IHDR', struct.pack('>IIBBBBB', width, height, 8, 6, 0, 0, 0))
    idat = chunk(b'IDAT', compressed)
    iend = chunk(b'IEND', b'')

    return header + ihdr + idat + iend

def avatar_icon_pixel(x, y, w, h):
    nx = (x / w) * 2.0 - 1.0  # -1.0 to 1.0
    ny = (y / h) * 2.0 - 1.0

    dist_center = math.sqrt(nx * nx + ny * ny)

    # Base background: Deep cosmic gradient
    # Top-left to bottom-right
    t = (nx + ny + 2.0) / 4.0
    t = max(0.0, min(1.0, t))
    bg_r = 11 * (1.0 - t) + 8 * t
    bg_g = 8 * (1.0 - t) + 6 * t
    bg_b = 28 * (1.0 - t) + 18 * t
    r, g, b, a = bg_r, bg_g, bg_b, 255

    # Center radial purple glow
    if dist_center < 0.85:
        glow = math.exp(-2.5 * dist_center * dist_center)
        r += 80 * glow
        g += 30 * glow
        b += 160 * glow

    # Safe circle boundary for round icon / card
    if dist_center > 0.98:
        return 0, 0, 0, 0

    # Outer Halo Ring
    ring_dist = abs(dist_center - 0.65)
    if ring_dist < 0.045:
        intensity = 1.0 - (ring_dist / 0.045)
        r = r * (1 - intensity) + 124 * intensity
        g = g * (1 - intensity) + 77 * intensity
        b = b * (1 - intensity) + 255 * intensity

    # Ear soundwave arcs
    # Left soundwave
    d_left_wave1 = math.sqrt((nx + 0.72)**2 + (ny - 0.0)**2)
    if abs(d_left_wave1 - 0.28) < 0.025 and -0.25 < ny < 0.25 and nx < -0.65:
        w_int = 1.0 - abs(d_left_wave1 - 0.28) / 0.025
        r, g, b = 0, 229 * w_int + g * (1 - w_int), 255 * w_int + b * (1 - w_int)

    # Right soundwave
    d_right_wave1 = math.sqrt((nx - 0.72)**2 + (ny - 0.0)**2)
    if abs(d_right_wave1 - 0.28) < 0.025 and -0.25 < ny < 0.25 and nx > 0.65:
        w_int = 1.0 - abs(d_right_wave1 - 0.28) / 0.025
        r, g, b = 0, 229 * w_int + g * (1 - w_int), 255 * w_int + b * (1 - w_int)

    # Core Sphere
    if dist_center < 0.52:
        sphere_depth = math.sqrt(max(0.0, 0.52 * 0.52 - dist_center * dist_center)) / 0.52
        base_s_r = 30 + 35 * sphere_depth
        base_s_g = 18 + 20 * sphere_depth
        base_s_b = 68 + 70 * sphere_depth

        # Inner Visor Plate: centered at (0, -0.02)
        vx = nx
        vy = ny + 0.03
        if abs(vx) < 0.28 and abs(vy) < 0.16:
            # Visor inner
            v_depth = 1.0 - (vx * vx / (0.28 * 0.28) + vy * vy / (0.16 * 0.16))
            if v_depth > 0:
                base_s_r = 8
                base_s_g = 5
                base_s_b = 18

                # Glowing Eyes: (-0.13, -0.03) and (0.13, -0.03)
                d_eye_l = math.sqrt((vx + 0.13)**2 + (vy + 0.02)**2)
                d_eye_r = math.sqrt((vx - 0.13)**2 + (vy + 0.02)**2)

                if d_eye_l < 0.065:
                    eye_int = 1.0 - (d_eye_l / 0.065)
                    base_s_r = 255 * (eye_int**3)
                    base_s_g = 229 * eye_int + 255 * (eye_int**3)
                    base_s_b = 255
                elif d_eye_r < 0.065:
                    eye_int = 1.0 - (d_eye_r / 0.065)
                    base_s_r = 255 * (eye_int**3)
                    base_s_g = 229 * eye_int + 255 * (eye_int**3)
                    base_s_b = 255
                elif abs(vy - 0.09) < 0.03 and abs(vx) < 0.14:
                    # Happy cyber smile curve
                    smile_target_y = 0.07 + 0.8 * (vx * vx)
                    dist_smile = abs(vy - smile_target_y)
                    if dist_smile < 0.025:
                        s_int = 1.0 - (dist_smile / 0.025)
                        base_s_r = 0
                        base_s_g = 255
                        base_s_b = 127

        # Forehead Diamond Spark at (0, -0.32)
        dx = abs(nx)
        dy = abs(ny + 0.32)
        if dx + dy < 0.07:
            spark_int = 1.0 - (dx + dy) / 0.07
            base_s_r = 100 + 155 * spark_int
            base_s_g = 229 + 26 * spark_int
            base_s_b = 255

        # Rim light on core sphere
        rim = abs(dist_center - 0.50)
        if rim < 0.025:
            r_int = 1.0 - rim / 0.025
            base_s_r = base_s_r * (1 - r_int) + 0 * r_int
            base_s_g = base_s_g * (1 - r_int) + 229 * r_int
            base_s_b = base_s_b * (1 - r_int) + 255 * r_int

        r, g, b = base_s_r, base_s_g, base_s_b

    return min(255, max(0, r)), min(255, max(0, g)), min(255, max(0, b)), a

def main():
    sizes = {
        'mipmap-mdpi': 48,
        'mipmap-hdpi': 72,
        'mipmap-xhdpi': 96,
        'mipmap-xxhdpi': 144,
        'mipmap-xxxhdpi': 192,
    }

    base_res = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), 'pocket-assistant', 'app', 'src', 'main', 'res')
    
    # Generate high-res 512x512 master PNG
    master_png_path = '/tmp/master_icon.png'
    png_data = create_png(512, 512, avatar_icon_pixel)
    with open(master_png_path, 'wb') as f:
        f.write(png_data)
    print(f"Generated master icon at {master_png_path}")

    # For each mipmap directory, resize and convert to webp using sips and cwebp
    for folder, size in sizes.items():
        dir_path = os.path.join(base_res, folder)
        os.makedirs(dir_path, exist_ok=True)
        tmp_png = f"/tmp/icon_{size}.png"
        
        # Resize using sips
        subprocess.run(['sips', '-z', str(size), str(size), master_png_path, '--out', tmp_png], check=True)
        
        # Convert to webp
        for name in ['ic_launcher.webp', 'ic_launcher_round.webp']:
            target_webp = os.path.join(dir_path, name)
            subprocess.run(['/opt/homebrew/bin/cwebp', '-q', '95', tmp_png, '-o', target_webp], check=True)
            print(f"Generated {target_webp} ({size}x{size})")

if __name__ == '__main__':
    main()

