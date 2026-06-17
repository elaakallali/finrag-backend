import sys
import shutil
from pathlib import Path
from pypdf import PdfReader, PdfWriter
from docling.document_converter import DocumentConverter
import re

pdf_path = sys.argv[1]

work_dir = Path("work")
blocks_dir = work_dir / "blocks"

if work_dir.exists():
    shutil.rmtree(work_dir)

blocks_dir.mkdir(parents=True)

# Découpage
reader = PdfReader(pdf_path)

block_size = 5
total_pages = len(reader.pages)

for start in range(0, total_pages, block_size):

    writer = PdfWriter()

    end = min(start + block_size, total_pages)

    for i in range(start, end):
        writer.add_page(reader.pages[i])

    block_file = blocks_dir / f"block_{start+1}_{end}.pdf"

    with open(block_file, "wb") as f:
        writer.write(f)

# Parsing Docling
converter = DocumentConverter()

all_markdown = ""

pdf_files = sorted(
    blocks_dir.glob("*.pdf"),
    key=lambda p: int(re.search(r"block_(\d+)_", p.name).group(1))
)

for pdf_file in pdf_files:

    print(f"Traitement : {pdf_file.name}")

    result = converter.convert(str(pdf_file))

    markdown = result.document.export_to_markdown()

    all_markdown += markdown + "\n\n"

output_file = work_dir / "output_final003.md"

with open(output_file, "w", encoding="utf-8") as f:
    f.write(all_markdown)

print(output_file)