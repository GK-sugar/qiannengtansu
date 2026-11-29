# -*- coding: utf-8 -*-
"""
将 docs/05-需求分析与功能差距报告.md 转换为排版良好的 Word 文档。
仅依赖 python-docx + lxml（均为环境自带）。
"""
import argparse
import os
import re
import sys

from docx import Document
from docx.enum.section import WD_ORIENT, WD_SECTION
from docx.enum.table import WD_TABLE_ALIGNMENT
from docx.enum.text import WD_ALIGN_PARAGRAPH, WD_BREAK, WD_LINE_SPACING
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Cm, Pt, RGBColor, Emu
from docx.opc.constants import RELATIONSHIP_TYPE as RT

# ----------------------------------------------------------------------------
# 基础配置
# ----------------------------------------------------------------------------
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.path.join(ROOT, "docs", "05-需求分析与功能差距报告.md")
OUT = os.path.join(ROOT, "docs", "黔能碳溯_需求分析与功能差距报告_v1.0.docx")

GREEN_DARK = RGBColor(0x12, 0x50, 0x3F)
GREEN = RGBColor(0x1F, 0x6F, 0x5C)
GREEN_LIGHT = RGBColor(0x2E, 0x8B, 0x6F)
GRAY = RGBColor(0x59, 0x59, 0x59)
GRAY_LIGHT = RGBColor(0x7F, 0x7F, 0x7F)
INK = RGBColor(0x1F, 0x29, 0x25)
WHITE = RGBColor(0xFF, 0xFF, 0xFF)
SAND = RGBColor(0xF4, 0xF8, 0xF5)
SAND_DARK = RGBColor(0xE6, 0xF0, 0xEA)

BODY_FONT = "宋体"
HEAD_FONT = "微软雅黑"
MONO_FONT = "Consolas"

PAGE_W = Cm(21.0)
PAGE_H = Cm(29.7)
MARGIN_LR = Cm(2.2)
MARGIN_TB = Cm(2.0)


def set_cn_font(run, name=None, size=None, bold=None, color=None, italic=None):
    name = name or BODY_FONT
    run.font.name = name
    rpr = run._element.get_or_add_rPr()
    rfonts = rpr.find(qn("w:rFonts"))
    if rfonts is None:
        rfonts = OxmlElement("w:rFonts")
        rpr.append(rfonts)
    rfonts.set(qn("w:ascii"), name)
    rfonts.set(qn("w:hAnsi"), name)
    rfonts.set(qn("w:eastAsia"), name)
    if size is not None:
        run.font.size = Pt(size)
    if bold is not None:
        run.font.bold = bold
    if italic is not None:
        run.font.italic = italic
    if color is not None:
        run.font.color.rgb = color


def shade(cell_or_par, hex_color):
    el = cell_or_par._tc if hasattr(cell_or_par, "_tc") else cell_or_par._p
    pr = el.get_or_add_tcPr() if hasattr(cell_or_par, "_tc") else el.get_or_add_pPr()
    shd = OxmlElement("w:shd")
    shd.set(qn("w:val"), "clear")
    shd.set(qn("w:color"), "auto")
    shd.set(qn("w:fill"), hex_color)
    pr.append(shd)


def set_cell_margins(cell, top=40, bottom=40, left=70, right=70):
    tcPr = cell._tc.get_or_add_tcPr()
    mar = OxmlElement("w:tcMar")
    for tag, val in (("top", top), ("bottom", bottom), ("start", left), ("end", right)):
        node = OxmlElement(f"w:{tag}")
        node.set(qn("w:w"), str(val))
        node.set(qn("w:type"), "dxa")
        mar.append(node)
    tcPr.append(mar)


def set_repeat_header(row):
    trPr = row._tr.get_or_add_trPr()
    node = OxmlElement("w:tblHeader")
    node.set(qn("w:val"), "true")
    trPr.append(node)


def set_cant_split(row):
    trPr = row._tr.get_or_add_trPr()
    node = OxmlElement("w:cantSplit")
    node.set(qn("w:val"), "true")
    trPr.append(node)


def set_table_borders(table, color="C9D9D0", size=4):
    tbl = table._tbl
    tblPr = tbl.tblPr
    borders = OxmlElement("w:tblBorders")
    for edge in ("top", "left", "bottom", "right", "insideH", "insideV"):
        el = OxmlElement(f"w:{edge}")
        el.set(qn("w:val"), "single")
        el.set(qn("w:sz"), str(size))
        el.set(qn("w:space"), "0")
        el.set(qn("w:color"), color)
        borders.append(el)
    tblPr.append(borders)


def clear_table_borders(table):
    tbl = table._tbl
    tblPr = tbl.tblPr
    borders = OxmlElement("w:tblBorders")
    for edge in ("top", "left", "bottom", "right", "insideH", "insideV"):
        el = OxmlElement(f"w:{edge}")
        el.set(qn("w:val"), "nil")
        borders.append(el)
    tblPr.append(borders)


def set_table_fixed(table):
    tblPr = table._tbl.tblPr
    layout = OxmlElement("w:tblLayout")
    layout.set(qn("w:type"), "fixed")
    tblPr.append(layout)


def add_hyperlink(paragraph, url, text, size=9, color=GREEN, bold=False):
    part = paragraph.part
    r_id = part.relate_to(url, RT.HYPERLINK, is_external=True)
    hyperlink = OxmlElement("w:hyperlink")
    hyperlink.set(qn("r:id"), r_id)
    run = OxmlElement("w:r")
    rPr = OxmlElement("w:rPr")
    rFonts = OxmlElement("w:rFonts")
    rFonts.set(qn("w:ascii"), BODY_FONT)
    rFonts.set(qn("w:hAnsi"), BODY_FONT)
    rFonts.set(qn("w:eastAsia"), BODY_FONT)
    rPr.append(rFonts)
    c = OxmlElement("w:color")
    c.set(qn("w:val"), "%02X%02X%02X" % (color[0], color[1], color[2]))
    rPr.append(c)
    u = OxmlElement("w:u")
    u.set(qn("w:val"), "single")
    rPr.append(u)
    sz = OxmlElement("w:sz")
    sz.set(qn("w:val"), str(int(size * 2)))
    rPr.append(sz)
    szcs = OxmlElement("w:szCs")
    szcs.set(qn("w:val"), str(int(size * 2)))
    rPr.append(szcs)
    if bold:
        b = OxmlElement("w:b")
        rPr.append(b)
    run.append(rPr)
    t = OxmlElement("w:t")
    t.set(qn("xml:space"), "preserve")
    t.text = text
    run.append(t)
    hyperlink.append(run)
    paragraph._p.append(hyperlink)


INLINE_RE = re.compile(r"(\*\*.+?\*\*|`[^`]+`|\[[^\]]+\]\([^)]+\))")


def add_inline(paragraph, text, size=10.5, color=INK, base_bold=False):
    text = text.replace("<br>", "\n")
    for token in INLINE_RE.split(text):
        if not token:
            continue
        if token.startswith("**") and token.endswith("**") and len(token) > 4:
            run = paragraph.add_run(token[2:-2])
            set_cn_font(run, BODY_FONT, size, True, color)
        elif token.startswith("`") and token.endswith("`") and len(token) > 2:
            run = paragraph.add_run(token[1:-1])
            set_cn_font(run, MONO_FONT, max(size - 1, 7.5), base_bold, RGBColor(0x7A, 0x3E, 0x1E))
        elif token.startswith("[") and "](" in token and token.endswith(")"):
            m = re.match(r"\[([^\]]+)\]\(([^)]+)\)", token)
            if m:
                add_hyperlink(paragraph, m.group(2), m.group(1), size=size - 0.5, bold=base_bold)
            else:
                run = paragraph.add_run(token)
                set_cn_font(run, BODY_FONT, size, base_bold, color)
        else:
            run = paragraph.add_run(token)
            set_cn_font(run, BODY_FONT, size, base_bold, color)


def para_border_bottom(paragraph, color="2E8B6F", size=12):
    pPr = paragraph._p.get_or_add_pPr()
    pbdr = OxmlElement("w:pBdr")
    bottom = OxmlElement("w:bottom")
    bottom.set(qn("w:val"), "single")
    bottom.set(qn("w:sz"), str(size))
    bottom.set(qn("w:space"), "4")
    bottom.set(qn("w:color"), color)
    pbdr.append(bottom)
    pPr.append(pbdr)


def add_page_number_footer(section):
    footer = section.footer
    p = footer.paragraphs[0]
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    run = p.add_run("第 ")
    set_cn_font(run, BODY_FONT, 8.5, False, GRAY)
    fld_begin = OxmlElement("w:fldChar")
    fld_begin.set(qn("w:fldCharType"), "begin")
    instr = OxmlElement("w:instrText")
    instr.set(qn("xml:space"), "preserve")
    instr.text = " PAGE "
    fld_sep = OxmlElement("w:fldChar")
    fld_sep.set(qn("w:fldCharType"), "separate")
    t = OxmlElement("w:t")
    t.text = "1"
    fld_end = OxmlElement("w:fldChar")
    fld_end.set(qn("w:fldCharType"), "end")
    run2 = p.add_run()
    run2._r.append(fld_begin)
    run2._r.append(instr)
    run2._r.append(fld_sep)
    run2._r.append(t)
    run2._r.append(fld_end)
    set_cn_font(run2, BODY_FONT, 8.5, False, GRAY)
    run3 = p.add_run(" 页")
    set_cn_font(run3, BODY_FONT, 8.5, False, GRAY)


def add_header(section, text_left, text_right):
    header = section.header
    p = header.paragraphs[0]
    p.text = ""
    p.alignment = WD_ALIGN_PARAGRAPH.LEFT
    p.paragraph_format.space_before = Pt(0)
    p.paragraph_format.space_after = Pt(0)
    run = p.add_run(text_left + "　|　" + text_right)
    set_cn_font(run, BODY_FONT, 8, False, GRAY_LIGHT)
    para_border_bottom(p, "D9E6DF", 6)


def set_section_layout(section, landscape=False):
    if landscape:
        section.orientation = WD_ORIENT.LANDSCAPE
        section.page_width = PAGE_H
        section.page_height = PAGE_W
        section.left_margin = Cm(1.6)
        section.right_margin = Cm(1.6)
        section.top_margin = Cm(1.6)
        section.bottom_margin = Cm(1.6)
    else:
        section.orientation = WD_ORIENT.PORTRAIT
        section.page_width = PAGE_W
        section.page_height = PAGE_H
        section.left_margin = MARGIN_LR
        section.right_margin = MARGIN_LR
        section.top_margin = MARGIN_TB
        section.bottom_margin = MARGIN_TB
    section.header_distance = Cm(0.9)
    section.footer_distance = Cm(0.9)


def add_new_section(doc, landscape=False):
    section = doc.add_section(WD_SECTION.NEW_PAGE)
    set_section_layout(section, landscape)
    section.header.is_linked_to_previous = True
    section.footer.is_linked_to_previous = True
    return section


# ----------------------------------------------------------------------------
# 样式
# ----------------------------------------------------------------------------
def setup_styles(doc):
    normal = doc.styles["Normal"]
    normal.font.name = BODY_FONT
    normal.font.size = Pt(10.5)
    normal.font.color.rgb = INK
    normal.paragraph_format.line_spacing = 1.45
    normal.paragraph_format.space_after = Pt(4)
    normal.paragraph_format.space_before = Pt(0)

    # 中文 eastAsia
    rpr = normal.element.get_or_add_rPr()
    rfonts = rpr.find(qn("w:rFonts"))
    if rfonts is None:
        rfonts = OxmlElement("w:rFonts")
        rpr.append(rfonts)
    rfonts.set(qn("w:eastAsia"), BODY_FONT)

    for name, size, color, before, after in (
        ("Heading 1", 20, GREEN_DARK, 18, 10),
        ("Heading 2", 15, GREEN_DARK, 14, 6),
        ("Heading 3", 12, GREEN, 10, 4),
    ):
        st = doc.styles[name]
        st.font.name = HEAD_FONT
        st.font.size = Pt(size)
        st.font.bold = True
        st.font.color.rgb = color
        st.paragraph_format.space_before = Pt(before)
        st.paragraph_format.space_after = Pt(after)
        st.paragraph_format.keep_with_next = True
        rpr = st.element.get_or_add_rPr()
        rfonts = rpr.find(qn("w:rFonts"))
        if rfonts is None:
            rfonts = OxmlElement("w:rFonts")
            rpr.append(rfonts)
        rfonts.set(qn("w:eastAsia"), HEAD_FONT)


# ----------------------------------------------------------------------------
# Markdown 解析
# ----------------------------------------------------------------------------
def display_width(s):
    return sum(2 if ord(ch) > 127 else 1 for ch in s)


def parse_table(lines, i):
    rows = []
    while i < len(lines) and lines[i].strip().startswith("|"):
        raw = lines[i].strip()
        if not re.match(r"^\|?[\s:\-|]+\|?$", raw):
            cells = [c.strip() for c in raw.strip("|").split("|")]
            rows.append(cells)
        i += 1
    return rows, i


def add_table(doc, rows, usable_width_cm):
    if not rows:
        return
    ncols = max(len(r) for r in rows)
    normalized = []
    for r in rows:
        r = r + [""] * (ncols - len(r))
        normalized.append(r[:ncols])

    table = doc.add_table(rows=len(normalized), cols=ncols)
    table.alignment = WD_TABLE_ALIGNMENT.CENTER
    table.autofit = False
    set_table_borders(table)
    set_table_fixed(table)

    # 列宽：按内容权重分配
    weights = []
    for c in range(ncols):
        w = max(display_width(normalized[r][c]) for r in range(len(normalized)))
        weights.append(max(6, min(34, w)))
    total = sum(weights)
    min_w = 1.55
    widths = [max(min_w, usable_width_cm * w / total) for w in weights]
    scale = usable_width_cm / sum(widths)
    widths = [w * scale for w in widths]
    for idx, w in enumerate(widths):
        table.columns[idx].width = Cm(w)

    for r, row in enumerate(normalized):
        tr = table.rows[r]
        set_cant_split(tr)
        for c, text in enumerate(row):
            cell = tr.cells[c]
            cell.width = Cm(widths[c])
            set_cell_margins(cell)
            p = cell.paragraphs[0]
            p.paragraph_format.space_before = Pt(1)
            p.paragraph_format.space_after = Pt(1)
            p.paragraph_format.line_spacing = 1.12
            if r == 0:
                shade(cell, "12503F")
                p.alignment = WD_ALIGN_PARAGRAPH.CENTER
                add_inline(p, text, size=8.3, color=WHITE, base_bold=True)
            else:
                if r % 2 == 0:
                    shade(cell, "F2F7F4")
                add_inline(p, text, size=8.0, color=INK)
    set_repeat_header(table.rows[0])
    # 表后留白
    p = doc.add_paragraph()
    p.paragraph_format.space_before = Pt(0)
    p.paragraph_format.space_after = Pt(2)


def add_code_block(doc, lines, usable_width_cm):
    table = doc.add_table(rows=1, cols=1)
    table.alignment = WD_TABLE_ALIGNMENT.CENTER
    table.autofit = False
    set_table_borders(table, color="D5E3DA", size=4)
    set_table_fixed(table)
    cell = table.cell(0, 0)
    cell.width = Cm(usable_width_cm)
    shade(cell, "F7FAF8")
    set_cell_margins(cell, top=90, bottom=90, left=120, right=80)
    first = True
    for line in lines:
        p = cell.paragraphs[0] if first else cell.add_paragraph()
        first = False
        p.paragraph_format.space_before = Pt(0)
        p.paragraph_format.space_after = Pt(0)
        p.paragraph_format.line_spacing_rule = WD_LINE_SPACING.EXACTLY
        p.paragraph_format.line_spacing = Pt(10.2)
        run = p.add_run(line if line else " ")
        # 英文用等宽 Consolas，中文用微软雅黑，避免中文变成方块
        run.font.name = MONO_FONT
        run.font.size = Pt(7.6)
        run.font.color.rgb = RGBColor(0x23, 0x33, 0x2C)
        rpr = run._element.get_or_add_rPr()
        rfonts = rpr.find(qn("w:rFonts"))
        if rfonts is None:
            rfonts = OxmlElement("w:rFonts")
            rpr.append(rfonts)
        rfonts.set(qn("w:ascii"), MONO_FONT)
        rfonts.set(qn("w:hAnsi"), MONO_FONT)
        rfonts.set(qn("w:eastAsia"), HEAD_FONT)
        np = OxmlElement("w:noProof")
        rpr.append(np)
    p = doc.add_paragraph()
    p.paragraph_format.space_before = Pt(0)
    p.paragraph_format.space_after = Pt(2)


# ----------------------------------------------------------------------------
# 封面 / 目录
# ----------------------------------------------------------------------------
def add_cover(doc, cover_lines, title="黔能碳溯", subtitle="需求分析与功能差距报告",
              tagline="贵州省能源碳足迹溯源与全流程可信存证平台"):
    # 顶部留白
    for _ in range(3):
        doc.add_paragraph()

    p = doc.add_paragraph()
    p.alignment = WD_ALIGN_PARAGRAPH.LEFT
    run = p.add_run(title)
    set_cn_font(run, HEAD_FONT, 30, True, GREEN_DARK)
    p.paragraph_format.space_after = Pt(2)

    p = doc.add_paragraph()
    run = p.add_run(subtitle)
    set_cn_font(run, HEAD_FONT, 22, True, GREEN)
    p.paragraph_format.space_after = Pt(8)
    para_border_bottom(p, "2E8B6F", 14)

    p = doc.add_paragraph()
    run = p.add_run(tagline)
    set_cn_font(run, HEAD_FONT, 11.5, False, GRAY)
    p.paragraph_format.space_before = Pt(8)
    p.paragraph_format.space_after = Pt(26)

    # 元信息
    meta = [
        ("文档版本", "v1.0"),
        ("编制日期", "2026-11-29"),
        ("编制依据", "项目代码与数据库、README、docs/01~04、国家/贵州省/欧盟公开政策与标准"),
        ("适用范围", "五端平台的功能规划、迭代排期、答辩说明与后续产品化"),
        ("状态图例", "✅ 已实现　🟡 部分实现　❌ 缺失　🔵 政策驱动新增"),
    ]
    table = doc.add_table(rows=len(meta), cols=2)
    table.autofit = False
    table.alignment = WD_TABLE_ALIGNMENT.LEFT
    set_table_borders(table, color="DCE8E1", size=4)
    set_table_fixed(table)
    table.columns[0].width = Cm(3.2)
    table.columns[1].width = Cm(12.6)
    for i, (k, v) in enumerate(meta):
        c0, c1 = table.rows[i].cells
        c0.width = Cm(3.2)
        c1.width = Cm(12.6)
        set_cell_margins(c0, top=60, bottom=60)
        set_cell_margins(c1, top=60, bottom=60)
        shade(c0, "EAF4EF")
        p0 = c0.paragraphs[0]
        add_inline(p0, k, size=9, color=GREEN_DARK, base_bold=True)
        p1 = c1.paragraphs[0]
        add_inline(p1, v, size=9, color=INK)

    # 底部说明
    for _ in range(4):
        doc.add_paragraph()
    p = doc.add_paragraph()
    p.alignment = WD_ALIGN_PARAGRAPH.LEFT
    run = p.add_run("说明：本报告把“原有功能”与“缺失功能”放在同一棵功能树中，便于看全貌；不代表所有缺口都需在短期内完成。")
    set_cn_font(run, BODY_FONT, 8.5, False, GRAY_LIGHT)
    p.paragraph_format.line_spacing = 1.3

    doc.add_page_break()


def add_toc(doc, entries):
    p = doc.add_paragraph()
    run = p.add_run("目　录")
    set_cn_font(run, HEAD_FONT, 18, True, GREEN_DARK)
    p.paragraph_format.space_after = Pt(4)
    para_border_bottom(p, "2E8B6F", 8)
    p = doc.add_paragraph()
    run = p.add_run("页码以 Word 自动分页为准；章节编号与正文一致。")
    set_cn_font(run, BODY_FONT, 8.5, False, GRAY_LIGHT)
    p.paragraph_format.space_after = Pt(10)

    table = doc.add_table(rows=len(entries), cols=2)
    table.autofit = False
    table.alignment = WD_TABLE_ALIGNMENT.LEFT
    set_table_borders(table, color="E3EEE7", size=4)
    set_table_fixed(table)
    table.columns[0].width = Cm(2.2)
    table.columns[1].width = Cm(13.8)
    for i, (num, title) in enumerate(entries):
        c0, c1 = table.rows[i].cells
        c0.width = Cm(2.2)
        c1.width = Cm(13.8)
        set_cell_margins(c0, top=50, bottom=50)
        set_cell_margins(c1, top=50, bottom=50)
        p0 = c0.paragraphs[0]
        add_inline(p0, num, size=9, color=GREEN, base_bold=True)
        p1 = c1.paragraphs[0]
        add_inline(p1, title, size=9.5, color=INK)
    doc.add_page_break()


# ----------------------------------------------------------------------------
# 主流程
# ----------------------------------------------------------------------------
def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--src", default=SRC)
    ap.add_argument("--out", default=OUT)
    ap.add_argument("--title", default="黔能碳溯")
    ap.add_argument("--subtitle", default="需求分析与功能差距报告")
    ap.add_argument("--tagline", default="贵州省能源碳足迹溯源与全流程可信存证平台")
    args = ap.parse_args()

    with open(args.src, "r", encoding="utf-8") as f:
        lines = f.read().splitlines()

    # 封面与正文分界
    first_break = 0
    for idx, line in enumerate(lines):
        if line.strip() == "<!-- pagebreak -->":
            first_break = idx
            break
    cover_lines = lines[:first_break]
    body = lines[first_break + 1:]

    doc = Document()
    set_section_layout(doc.sections[0], landscape=False)
    setup_styles(doc)
    add_header(doc.sections[0], f"{args.title} · {args.subtitle}", "v1.0 · 2026-11-29")
    add_page_number_footer(doc.sections[0])

    add_cover(doc, cover_lines, args.title, args.subtitle, args.tagline)

    # 目录：取 ## 与 10.1/10.2/10.3
    toc = []
    for line in body:
        if line.startswith("## "):
            title = line[3:].strip()
            num = title.split(".")[0] if re.match(r"^\d+\.", title) else "附录"
            toc.append((num, title))
    add_toc(doc, toc)

    i = 0
    usable = 21.0 - 2 * 2.2  # cm
    pending_break = False
    warnings = []

    while i < len(body):
        raw = body[i]
        line = raw.rstrip()
        stripped = line.strip()

        if stripped == "<!-- pagebreak -->":
            pending_break = True
            i += 1
            continue
        if stripped == "<!-- landscape -->":
            add_new_section(doc, landscape=True)
            usable = 29.7 - 2 * 1.6
            pending_break = False
            i += 1
            continue
        if stripped == "<!-- portrait -->":
            add_new_section(doc, landscape=False)
            usable = 21.0 - 2 * 2.2
            pending_break = False
            i += 1
            continue

        if not stripped:
            i += 1
            continue

        # 标题
        if stripped.startswith("### "):
            p = doc.add_paragraph(style="Heading 3")
            if pending_break:
                p.paragraph_format.page_break_before = True
                pending_break = False
            add_inline(p, stripped[4:], size=12, color=GREEN, base_bold=True)
            i += 1
            continue
        if stripped.startswith("## "):
            p = doc.add_paragraph(style="Heading 2")
            if pending_break:
                p.paragraph_format.page_break_before = True
                pending_break = False
            add_inline(p, stripped[3:], size=15, color=GREEN_DARK, base_bold=True)
            i += 1
            continue
        if stripped.startswith("# "):
            p = doc.add_paragraph(style="Heading 1")
            if pending_break:
                p.paragraph_format.page_break_before = True
                pending_break = False
            add_inline(p, stripped[2:], size=20, color=GREEN_DARK, base_bold=True)
            i += 1
            continue

        if pending_break:
            doc.add_page_break()
            pending_break = False

        # 代码块
        if stripped.startswith("```"):
            i += 1
            code = []
            while i < len(body) and not body[i].strip().startswith("```"):
                code.append(body[i])
                i += 1
            i += 1
            add_code_block(doc, code, usable)
            continue

        # 表格
        if stripped.startswith("|"):
            rows, i = parse_table(body, i)
            # 检查列数
            cols = set(len(r) for r in rows)
            if len(cols) > 1:
                warnings.append(f"表格列数不一致：{sorted(cols)}，行首：{rows[0][0] if rows else ''}")
            add_table(doc, rows, usable)
            continue

        # 引用
        if stripped.startswith(">"):
            text = stripped.lstrip("> ").strip()
            p = doc.add_paragraph()
            p.paragraph_format.left_indent = Cm(0.4)
            p.paragraph_format.space_before = Pt(2)
            p.paragraph_format.space_after = Pt(6)
            p.paragraph_format.line_spacing = 1.35
            # 左侧竖线
            pPr = p._p.get_or_add_pPr()
            pbdr = OxmlElement("w:pBdr")
            left = OxmlElement("w:left")
            left.set(qn("w:val"), "single")
            left.set(qn("w:sz"), "18")
            left.set(qn("w:space"), "8")
            left.set(qn("w:color"), "2E8B6F")
            pbdr.append(left)
            pPr.append(pbdr)
            add_inline(p, text, size=9.5, color=GRAY)
            i += 1
            continue

        # 列表
        m = re.match(r"^(\s*)[-*]\s+(.*)$", line)
        if m:
            level = len(m.group(1)) // 2
            p = doc.add_paragraph(style="List Bullet")
            p.paragraph_format.left_indent = Cm(0.6 + 0.6 * level)
            p.paragraph_format.first_line_indent = Cm(-0.4)
            p.paragraph_format.space_after = Pt(2)
            add_inline(p, m.group(2), size=10.3)
            i += 1
            continue
        m = re.match(r"^(\s*)(\d+)\.\s+(.*)$", line)
        if m:
            p = doc.add_paragraph()
            p.paragraph_format.left_indent = Cm(0.95)
            p.paragraph_format.first_line_indent = Cm(-0.5)
            p.paragraph_format.space_after = Pt(2)
            p.paragraph_format.line_spacing = 1.4
            run = p.add_run(m.group(2) + ". ")
            set_cn_font(run, BODY_FONT, 10.3, True, GREEN)
            add_inline(p, m.group(3), size=10.3)
            i += 1
            continue

        # 普通段落
        p = doc.add_paragraph()
        p.paragraph_format.first_line_indent = Cm(0.74)
        p.paragraph_format.space_after = Pt(4)
        add_inline(p, stripped, size=10.5)
        i += 1

    # 文档属性
    doc.core_properties.title = f"{args.title} · {args.subtitle}"
    doc.core_properties.subject = "贵州省能源碳足迹溯源平台需求分析、功能清单与差距分析"
    doc.core_properties.author = "黔能碳溯项目组"
    doc.core_properties.keywords = "煤炭管控, 碳核算, CBAM, 贵州, 需求分析, 功能树"
    doc.core_properties.comments = "基于项目代码与 2025-2026 年国家/贵州/欧盟政策标准编制"

    os.makedirs(os.path.dirname(os.path.abspath(args.out)), exist_ok=True)
    doc.save(args.out)

    print("OUT:", args.out)
    print("SIZE:", os.path.getsize(args.out))
    print("TOC:", len(toc))
    for w in warnings:
        print("WARN:", w)


if __name__ == "__main__":
    main()
