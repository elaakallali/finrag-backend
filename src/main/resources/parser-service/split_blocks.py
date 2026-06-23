import os
import sys
from pathlib import Path

from pypdf import PdfReader, PdfWriter

BASE_DIR = Path(__file__).resolve().parent
blocks_dir = BASE_DIR / "blocks"
blocks_dir.mkdir(exist_ok=True)

for pdf_file in blocks_dir.glob("*.pdf"):
    os.remove(pdf_file)

pdf_path = sys.argv[1]
reader = PdfReader(pdf_path)

block_size = 5
total_pages = len(reader.pages)

for start in range(0, total_pages, block_size):
    writer = PdfWriter()
    end = min(start + block_size, total_pages)

    for i in range(start, end):
        writer.add_page(reader.pages[i])

    filename = blocks_dir / f"block_{start + 1}_{end}.pdf"

    with open(filename, "wb") as file:
        writer.write(file)

print("TERMINE")
