import os
from PIL import Image, ImageDraw, ImageFont, ImageFilter

def get_font(name, size, bold=False):
    font_paths = [
        f"C:/Windows/Fonts/{name}{'bd' if bold and name=='arial' else ('b' if bold else '')}.ttf",
        f"C:/Windows/Fonts/{name}.ttf",
        "C:/Windows/Fonts/arial.ttf"
    ]
    for p in font_paths:
        if os.path.exists(p):
            try:
                return ImageFont.truetype(p, size)
            except Exception:
                pass
    return ImageFont.load_default()

def draw_rounded_rect(draw, bbox, radius, fill, outline=None, width=1):
    draw.rounded_rectangle(bbox, radius=radius, fill=fill, outline=outline, width=width)

# -------------------------------------------------------------
# 1. Gráfico de Funciones (1024 x 500 px)
# -------------------------------------------------------------
def generate_feature_graphic():
    width, height = 1024, 500
    img = Image.new("RGB", (width, height), (15, 23, 42)) # Slate dark #0F172A
    draw = ImageDraw.Draw(img)

    for y in range(height):
        ratio = y / float(height)
        r = int(15 * (1 - ratio) + 30 * ratio)
        g = int(23 * (1 - ratio) + 27 * ratio)
        b = int(42 * (1 - ratio) + 75 * ratio)
        draw.line([(0, y), (width, y)], fill=(r, g, b))

    glow = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    glow_draw = ImageDraw.Draw(glow)
    glow_draw.ellipse((600, 50, 1050, 500), fill=(99, 102, 241, 40))
    glow_draw.ellipse((50, -100, 500, 350), fill=(16, 185, 129, 25))
    glow = glow.filter(ImageFilter.GaussianBlur(50))
    img.paste(glow, (0, 0), glow)
    draw = ImageDraw.Draw(img)

    logo_path = "certificados/logo_play_store.png"
    if not os.path.exists(logo_path):
        logo_path = "logo.jpg"
    
    if os.path.exists(logo_path):
        logo_img = Image.open(logo_path).convert("RGBA")
        logo_size = 280
        logo_img = logo_img.resize((logo_size, logo_size), Image.Resampling.LANCZOS)
        
        shadow = Image.new("RGBA", (width, height), (0, 0, 0, 0))
        s_draw = ImageDraw.Draw(shadow)
        s_draw.ellipse((680, 120, 680 + logo_size + 20, 120 + logo_size + 20), fill=(0, 0, 0, 90))
        shadow = shadow.filter(ImageFilter.GaussianBlur(25))
        img.paste(shadow, (0, 0), shadow)
        img.paste(logo_img, (690, 110), logo_img)

    font_badge = get_font("segoeui", 18, bold=True)
    font_title = get_font("segoeui", 64, bold=True)
    font_sub = get_font("segoeui", 26, bold=False)
    font_pill = get_font("segoeui", 18, bold=True)

    draw_rounded_rect(draw, (80, 75, 380, 115), radius=12, fill=(30, 41, 59), outline=(99, 102, 241), width=2)
    draw.text((95, 83), "⚡ INTELIGENCIA ARTIFICIAL LOCAL", font=font_badge, fill=(165, 180, 252))

    draw.text((80, 135), "KARDIA", font=font_title, fill=(248, 250, 252))
    draw.text((80, 220), "Crea Flashcards de tus apuntes y PDFs\ncon IA sin conexión a internet", font=font_sub, fill=(203, 213, 225))

    pills = [
        ("🔒 100% Offline & Privado", (80, 340, 310, 385), (16, 185, 129)),
        ("🔄 Sincroniza con AnkiDroid", (325, 340, 585, 385), (99, 102, 241)),
        ("🧠 Modelos Gemma Locales", (80, 400, 325, 445), (236, 72, 153)),
    ]
    for text, bbox, border_col in pills:
        draw_rounded_rect(draw, bbox, radius=10, fill=(30, 41, 59), outline=border_col, width=2)
        draw.text((bbox[0] + 18, bbox[1] + 10), text, font=font_pill, fill=(241, 245, 249))

    out_path = "certificados/grafico_funciones_1024x500.png"
    img.save(out_path, "PNG", quality=95)
    print(f"-> Generado Gráfico de Funciones en '{out_path}' (1024x500)")

# -------------------------------------------------------------
# 2. Capturas de Pantalla de Teléfono (1080 x 1920 px - 9:16)
# -------------------------------------------------------------
def make_phone_base(header_title, subtitle):
    w, h = 1080, 1920
    img = Image.new("RGB", (w, h), (15, 23, 42))
    draw = ImageDraw.Draw(img)

    f_status = get_font("segoeui", 28, bold=True)
    draw.text((60, 35), "09:41", font=f_status, fill=(203, 213, 225))
    draw.text((920, 35), "5G  100%", font=f_status, fill=(203, 213, 225))

    draw_rounded_rect(draw, (40, 100, 1040, 230), radius=20, fill=(30, 41, 59), outline=(51, 65, 85), width=2)
    f_head = get_font("segoeui", 42, bold=True)
    f_sub = get_font("segoeui", 26, bold=False)
    draw.text((70, 125), header_title, font=f_head, fill=(248, 250, 252))
    draw.text((70, 178), subtitle, font=f_sub, fill=(148, 163, 184))

    draw_rounded_rect(draw, (0, 1780, 1080, 1920), radius=0, fill=(15, 23, 42), outline=(51, 65, 85), width=1)
    f_nav = get_font("segoeui", 28, bold=True)
    draw.text((120, 1830), "⚡ Generador", font=f_nav, fill=(99, 102, 241))
    draw.text((470, 1830), "📚 Mazos", font=f_nav, fill=(148, 163, 184))
    draw.text((790, 1830), "⚙️ Ajustes", font=f_nav, fill=(148, 163, 184))

    return img, draw

def generate_screenshot_1():
    img, draw = make_phone_base("Kardia • Generador IA", "Convierte texto y documentos en tarjetas Anki")
    f_title = get_font("segoeui", 32, bold=True)
    f_body = get_font("segoeui", 26, bold=False)
    f_btn = get_font("segoeui", 34, bold=True)

    draw_rounded_rect(draw, (50, 260, 1030, 410), radius=20, fill=(30, 41, 59), outline=(99, 102, 241), width=2)
    draw.text((80, 285), "🧠 Modelo de IA Seleccionado", font=f_title, fill=(248, 250, 252))
    draw.text((80, 335), "Gemma 2B IT (MediaPipe LiteRT • Ejecución Local)", font=f_body, fill=(16, 185, 129))

    draw_rounded_rect(draw, (50, 440, 1030, 940), radius=20, fill=(30, 41, 59), outline=(51, 65, 85), width=2)
    draw.text((80, 470), "📄 Texto de Estudio o Temario", font=f_title, fill=(248, 250, 252))
    sample_text = (
        "El sistema renina-angiotensina-aldosterona (SRAA) regula la presión\n"
        "arterial y el equilibrio electrolítico.\n\n"
        "Cuando disminuye la perfusión renal, las células yuxtaglomerulares\n"
        "secretan renina, que convierte el angiotensinógeno hepático en\n"
        "angiotensina I. La ECA pulmonar la transforma en angiotensina II,\n"
        "potente vasoconstrictor que además estimula la secreción de aldosterona."
    )
    draw.text((80, 530), sample_text, font=f_body, fill=(203, 213, 225))

    draw_rounded_rect(draw, (80, 840, 390, 910), radius=14, fill=(51, 65, 85))
    draw.text((105, 855), "📎 Importar PDF / Texto", font=get_font("segoeui", 24, bold=True), fill=(248, 250, 252))

    draw_rounded_rect(draw, (50, 970, 1030, 1080), radius=24, fill=(99, 102, 241))
    draw.text((250, 1000), "✨ Generar Flashcards con IA", font=f_btn, fill=(255, 255, 255))

    draw_rounded_rect(draw, (50, 1120, 1030, 1430), radius=20, fill=(30, 41, 59), outline=(16, 185, 129), width=2)
    draw.text((80, 1145), "🃏 Tarjeta 1 Generada (Anverso / Reverso)", font=f_title, fill=(16, 185, 129))
    draw.text((80, 1205), "Pregunta: ¿Qué enzima convierte la angiotensina I en angiotensina II?", font=f_body, fill=(248, 250, 252))
    draw.text((80, 1265), "Respuesta: La ECA a nivel pulmonar.", font=f_body, fill=(148, 163, 184))
    
    draw_rounded_rect(draw, (80, 1335, 450, 1405), radius=14, fill=(16, 185, 129))
    draw.text((105, 1352), "✓ Guardar en Mazo Anki", font=get_font("segoeui", 24, bold=True), fill=(255, 255, 255))

    p = "certificados/capturas/captura_1_generador_ia.png"
    img.save(p, "PNG")
    print(f"-> Generada {p}")

def generate_screenshot_2():
    img, draw = make_phone_base("Biblioteca de Mazos", "Tus colecciones organizadas y sincronizadas")
    f_title = get_font("segoeui", 34, bold=True)
    f_body = get_font("segoeui", 26, bold=False)
    f_tag = get_font("segoeui", 22, bold=True)

    decks = [
        ("🫀 Fisiología y Cardiología", "48 tarjetas • Repaso pendiente: 14", "Sincronizado con AnkiDroid", (16, 185, 129)),
        ("💊 Farmacología Clínica", "72 tarjetas • Repaso pendiente: 8", "Exportable a .apkg", (99, 102, 241)),
        ("🧬 Genética Médica", "35 tarjetas • Completado hoy", "IA Local Gemma", (236, 72, 153)),
        ("⚖️ Legislación Sanitaria", "24 tarjetas • Repaso pendiente: 5", "Sincronizado con AnkiDroid", (16, 185, 129))
    ]

    top = 270
    for title, desc, tag, tag_col in decks:
        draw_rounded_rect(draw, (50, top, 1030, top + 200), radius=20, fill=(30, 41, 59), outline=(51, 65, 85), width=2)
        draw.text((80, top + 30), title, font=f_title, fill=(248, 250, 252))
        draw.text((80, top + 85), desc, font=f_body, fill=(148, 163, 184))
        
        draw_rounded_rect(draw, (80, top + 130, 450, top + 175), radius=10, fill=(15, 23, 42), outline=tag_col, width=1)
        draw.text((95, top + 140), tag, font=f_tag, fill=tag_col)

        draw_rounded_rect(draw, (800, top + 70, 990, top + 140), radius=14, fill=(99, 102, 241))
        draw.text((835, top + 87), "Estudiar", font=get_font("segoeui", 24, bold=True), fill=(255, 255, 255))
        top += 230

    draw_rounded_rect(draw, (50, top + 20, 1030, top + 260), radius=20, fill=(30, 41, 59), outline=(99, 102, 241), width=2)
    draw.text((80, top + 45), "📊 Resumen de Estudio", font=f_title, fill=(248, 250, 252))
    draw.text((80, top + 105), "Retención Global: 92% • Tarjetas dominadas: 179", font=f_body, fill=(203, 213, 225))
    draw.text((80, top + 155), "Algoritmo de Repaso Espaciado Activo (SM-2 / Anki)", font=f_body, fill=(16, 185, 129))

    p = "certificados/capturas/captura_2_biblioteca_mazos.png"
    img.save(p, "PNG")
    print(f"-> Generada {p}")

def generate_screenshot_3():
    img, draw = make_phone_base("Sesión de Estudio", "Mazo: Fisiología y Cardiología")
    f_title = get_font("segoeui", 34, bold=True)
    f_body = get_font("segoeui", 28, bold=False)
    f_btn = get_font("segoeui", 26, bold=True)

    draw.text((70, 260), "Tarjeta 7 de 25", font=get_font("segoeui", 26, bold=True), fill=(148, 163, 184))
    draw_rounded_rect(draw, (70, 300, 1010, 315), radius=8, fill=(51, 65, 85))
    draw_rounded_rect(draw, (70, 300, 450, 315), radius=8, fill=(99, 102, 241))

    draw_rounded_rect(draw, (50, 360, 1030, 1250), radius=28, fill=(30, 41, 59), outline=(99, 102, 241), width=3)
    
    draw_rounded_rect(draw, (80, 400, 270, 445), radius=10, fill=(99, 102, 241))
    draw.text((105, 410), "ANVERSO", font=get_font("segoeui", 22, bold=True), fill=(255, 255, 255))
    draw.text((80, 480), "¿Cuál es la función principal del nódulo sinusal\nen el ciclo cardíaco?", font=f_title, fill=(248, 250, 252))

    draw.line([(80, 680), (1000, 680)], fill=(51, 65, 85), width=2)

    draw_rounded_rect(draw, (80, 720, 270, 765), radius=10, fill=(16, 185, 129))
    draw.text((105, 730), "REVERSO", font=get_font("segoeui", 22, bold=True), fill=(255, 255, 255))
    ans_text = (
        "Es el marcapasos natural del corazón.\n\n"
        "Genera espontáneamente los impulsos eléctricos que\n"
        "inician la despolarización y contracción auricular,\n"
        "determinando la frecuencia cardíaca normal (60-100 lpm)."
    )
    draw.text((80, 800), ans_text, font=f_body, fill=(203, 213, 225))

    draw.text((70, 1310), "¿Cómo recordarás esta tarjeta?", font=get_font("segoeui", 28, bold=True), fill=(248, 250, 252))

    buttons = [
        ("Otra vez\n< 1 min", (50, 1370, 265, 1490), (239, 68, 68)),
        ("Difícil\n1 día", (295, 1370, 510, 1490), (249, 115, 22)),
        ("Bien\n3 días", (540, 1370, 755, 1490), (59, 130, 246)),
        ("Fácil\n7 días", (785, 1370, 1030, 1490), (16, 185, 129)),
    ]

    for label, bbox, col in buttons:
        draw_rounded_rect(draw, bbox, radius=18, fill=col)
        lines = label.split("\n")
        draw.text((bbox[0] + 35, bbox[1] + 25), lines[0], font=f_btn, fill=(255, 255, 255))
        draw.text((bbox[0] + 45, bbox[1] + 68), lines[1], font=get_font("segoeui", 22, bold=False), fill=(255, 255, 255))

    p = "certificados/capturas/captura_3_estudio_flashcards.png"
    img.save(p, "PNG")
    print(f"-> Generada {p}")

if __name__ == "__main__":
    os.makedirs("certificados/capturas", exist_ok=True)
    generate_feature_graphic()
    generate_screenshot_1()
    generate_screenshot_2()
    generate_screenshot_3()
    print("ALL_ASSETS_GENERATED_SUCCESSFULLY")
