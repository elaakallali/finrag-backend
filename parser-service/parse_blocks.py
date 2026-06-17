from docling.document_converter import DocumentConverter
from pathlib import Path
import re
import time

converter = DocumentConverter()

blocks_dir = Path("blocks")

all_markdown = ""
print("DOSSIER =", blocks_dir.resolve())

for f in blocks_dir.glob("*.pdf"):
    print("FICHIER =", f.name)

# Tri numérique des blocs
pdf_files = sorted(
    blocks_dir.glob("*.pdf"),
    key=lambda p: int(re.search(r"block_(\d+)_", p.name).group(1))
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

    except Exception as e:
        print(f"ERREUR : {pdf_file.name}")
        print(e)

with open("output_final002.md", "w", encoding="utf-8") as f:
    f.write(all_markdown)

print("TERMINÉ")