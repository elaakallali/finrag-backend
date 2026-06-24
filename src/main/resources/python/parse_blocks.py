import re
import sys
import time
from pathlib import Path

from docling.document_converter import DocumentConverter

PROJECT_ROOT = Path(__file__).resolve().parents[4]
blocks_dir = PROJECT_ROOT / "blocks"

if len(sys.argv) < 2:
    raise SystemExit("Usage: parse_blocks.py <output_markdown_path>")

output_file = Path(sys.argv[1])
output_file.parent.mkdir(parents=True, exist_ok=True)

converter = DocumentConverter()
all_markdown = ""

print("DOSSIER =", blocks_dir.resolve())

for pdf_file in blocks_dir.glob("*.pdf"):
    print("FICHIER =", pdf_file.name)

pdf_files = sorted(
    blocks_dir.glob("*.pdf"),
    key=lambda path: int(re.search(r"block_(\d+)_", path.name).group(1)),
)

for pdf_file in pdf_files:
    print(f"Traitement : {pdf_file.name}")

    try:
        start = time.time()
        result = converter.convert(str(pdf_file))
        elapsed = round(time.time() - start, 2)
        print(f"Temps : {elapsed} sec")

        markdown = result.document.export_to_markdown()
        all_markdown += markdown + "\n\n"
        print("OK")

    except Exception as error:
        print(f"ERREUR : {pdf_file.name}")
        print(error)

with open(output_file, "w", encoding="utf-8") as file:
    file.write(all_markdown)

print("TERMINÉ")
