"""Check the synthetic files produced by ExportSamples without app-specific readers."""
from io import BytesIO
from pathlib import Path
from xml.etree import ElementTree as ET
from zipfile import ZipFile

from docx import Document
from openpyxl import load_workbook
from PIL import Image
from pypdf import PdfReader

ROOT = Path(__file__).resolve().parents[1] / "work" / "qa" / "exports"
checked = 0


def verify(ok, label):
    global checked
    if not ok:
        raise AssertionError(label)
    checked += 1


def validate_office(path, full, spreadsheet=False):
    with ZipFile(path) as archive:
        verify(archive.testzip() is None, "CRC " + path.name)
        for entry in archive.namelist():
            if entry.endswith((".xml", ".rels")):
                ET.fromstring(archive.read(entry))
        xml = archive.read("xl/worksheets/sheet1.xml" if spreadsheet else "word/document.xml").decode()
        for value in ("合成姓名甲", "00123456789012345678", "合成姓名乙", "0000400"):
            verify((value in xml) == full, path.name + " personal field " + value)
        verify(("档案柜十二" in xml) == (full and spreadsheet), path.name + " location")
        verify(not any(v in xml for v in ("原文测试值", "故事测试值", "备注测试值")), path.name + " metadata")
        verify("虚构 学校" in xml, path.name + " XML control replacement")
        if spreadsheet:
            verify("考试_x005F_x2026_秋季 _x005F_x0041_ _x005F_x005F_ _x005F_xD83C__x005F_xDFC5_ _X0041_" in xml,
                   path.name + " preserves literal Excel character escapes")


def validate_page(doc):
    verify(len(doc.sections) == 1, "single A4 section")
    section = doc.sections[0]
    verify((section.page_width.twips, section.page_height.twips) == (11906, 16838), "portrait A4")
    width = section.page_width - section.left_margin - section.right_margin
    verify(width == 9360 * 635, "print width")
    for shape in doc.inline_shapes:
        verify(shape.width <= width, "image inside A4 print area")
    for table in doc.tables:
        verify(sum(col.width for col in table.columns) == width, "table fits print area")
        verify(len(table._tbl.xpath("w:tr[1]/w:trPr/w:tblHeader")) == 1, "repeat header")
        verify(len(table._tbl.xpath("w:tr/w:trPr/w:cantSplit")) == len(table.rows), "avoid split rows")


for full in (True, False):
    suffix = "-full" if full else "-basic"
    for mode in ("proof", "text", "table"):
        path = ROOT / (mode + suffix + ".docx")
        validate_office(path, full)
        doc = Document(path)
        validate_page(doc)
        text = "\n".join(p.text for p in doc.paragraphs)
        if mode == "table":
            table = doc.tables[0]
            verify((len(table.rows), len(table.columns)) == (3, 5), "Word dimensions")
            text += "\n".join(cell.text for row in table.rows for cell in row.cells)
        elif mode == "text":
            verify("2024年2月29日" in text and "2025年3月" in text, "date precision")
        else:
            verify("长期" in text and "2024-02-29" in text, "proof dates")
        verify("奖项 & <A> 🏅" in text and "=1+2" in text, path.name + " Unicode and markup")
        verify(len(doc.inline_shapes) == (2 if full and mode == "proof" else 0), "image selection")
    path = ROOT / ("ledger" + suffix + ".xlsx")
    validate_office(path, full, True)
    wb = load_workbook(path)
    ws = wb.active
    verify(ws.max_row == 3 and ws.freeze_panes == "A2", "spreadsheet dimensions")
    verify(ws["B2"].value == "奖项 & <A> 🏅", "spreadsheet Unicode")
    verify(ws["B3"].data_type == "s" and ws["B3"].value == "=1+2", "literal spreadsheet text")
    values = [c.value for c in ws[2]]
    verify(("00123456789012345678" in values) == full, "leading zero and long ID")
    verify("长期" in [c.value for c in ws[3]], "indefinite expiry")
    wb.close()

packed = Document(ROOT / "proof-packed.docx")
validate_page(packed)
verify(len(packed.element.body.xpath("w:p/w:pPr/w:pageBreakBefore")) == 1, "proof page break")
long_table = Document(ROOT / "table-long.docx")
validate_page(long_table)
verify(len(long_table.tables[0].rows) == 61, "long table completeness")
contents = "\n".join(p.text for p in packed.paragraphs)
for key in ("合成姓名甲", "00123456789012345678", "学时　36", "专业　机械工程", "成绩　92.5", "有效期至　2032-09-14"):
    verify(contents.count(key) == 2, "both complete proofs preserve " + key)
verify("联合实践训练阶段成果展示证明" in contents and "联合活动组委会" in contents, "wrapped fields retained")
verify(len(packed.inline_shapes) == 2, "images retained on complete proofs")
short, wrapped = packed.inline_shapes
verify(0 < wrapped.height < short.height < 3800000, "reserve space for all proof fields and wrapping")
for shape in packed.inline_shapes:
    verify(abs(shape.width * 2 - shape.height) <= 1, "proof image aspect ratio")
verify(len(Document(ROOT / "proof-full.docx").inline_shapes) == 2, "sparse proof images retained")
verify(Document(ROOT / "proof-full.docx").inline_shapes[1].height == 4650000, "preserve sparse proof image scale")

for limit in (0, 2, 5):
    pdf = ROOT / f"data{limit}.pdf"
    zipfile = ROOT / f"data{limit}.zip"
    if limit:
        for item in (pdf, zipfile):
            verify(item.stat().st_size <= limit * 1_000_000, item.name + " size")
    pages = PdfReader(pdf, strict=True).pages
    verify(len(pages) == 4, "one index and three pages")
    for n, page in enumerate(pages, 1):
        verify((page.mediabox.width > page.mediabox.height) == (n == 2), "PDF orientation")
        verify(len(page.images) == 1, "PDF image")
        verify(f"{n} / 4" in page.extract_text(), "PDF pagination")
    with ZipFile(zipfile) as archive:
        verify(archive.testzip() is None, "ZIP CRC")
        verify(archive.namelist() == ["001/001.jpg", "001/002.jpg", "002/001.jpg"], "ZIP names")
        for n, entry in enumerate(archive.namelist()):
            with Image.open(BytesIO(archive.read(entry))) as picture:
                verify(picture.format == "JPEG" and (picture.width > picture.height) == (n == 0), "ZIP JPEG")
                picture.verify()

print(f"16 export files, {checked} checks passed")
