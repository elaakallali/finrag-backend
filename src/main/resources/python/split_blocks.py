import sys
from pypdf import PdfReader, PdfWriter
import os
from pathlib import Path
import os

blocks_dir = Path("blocks")
blocks_dir.mkdir(exist_ok=True)

for f in blocks_dir.glob("*.pdf"):
    os.remove(f)
pdf_path = sys.argv[1]

reader = PdfReader(pdf_path)

os.makedirs("blocks", exist_ok=True)

block_size = 5
total_pages = len(reader.pages)

for start in range(0, total_pages, block_size):

    writer = PdfWriter()

    end = min(start + block_size, total_pages)

    for i in range(start, end):
        writer.add_page(reader.pages[i])

    filename = f"blocks/block_{start+1}_{end}.pdf"

    with open(filename, "wb") as f:
        writer.write(f)

print("TERMINE")