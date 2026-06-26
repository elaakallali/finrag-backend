import re
import sys
import time
import traceback
from pathlib import Path

from docling.datamodel.base_models import InputFormat
from docling.datamodel.pipeline_options import PdfPipelineOptions
from docling.document_converter import DocumentConverter, PdfFormatOption

PROJECT_ROOT = Path(__file__).resolve().parents[4]
blocks_dir = PROJECT_ROOT / "blocks"

if len(sys.argv) < 2:
    raise SystemExit("Usage: parse_blocks.py <output_markdown_path>")

output_file = Path(sys.argv[1])
output_file.parent.mkdir(parents=True, exist_ok=True)

# OCR desactive : les PDF financiers sont numeriques (texte selectionnable).
# L'OCR (RapidOCR) saturait la memoire et provoquait un crash natif (std::bad_alloc).
pipeline_options = PdfPipelineOptions()
pipeline_options.do_ocr = False
pipeline_options.do_table_structure = True
pipeline_options.table_structure_options.do_cell_matching = True
print("DOSSIER =", blocks_dir.resolve())

pdf_files_found = list(blocks_dir.glob("*.pdf"))
for pdf_file in pdf_files_found:
    print("FICHIER =", pdf_file.name)

if not pdf_files_found:
    print("ERREUR : aucun fichier PDF trouve dans", blocks_dir)
    sys.exit(1)

try:
    pdf_files = sorted(
        pdf_files_found,
        key=lambda path: int(re.search(r"block_(\d+)_", path.name).group(1)),
    )
except Exception:
    print("ERREUR lors du tri des fichiers PDF :")
    traceback.print_exc()
    sys.exit(1)

try:
    converter = DocumentConverter(
        format_options={
            InputFormat.PDF: PdfFormatOption(pipeline_options=pipeline_options)
        }
    )
except Exception:
    print("ERREUR lors de l'initialisation de DocumentConverter :")
    traceback.print_exc()
    sys.exit(1)

all_markdown = ""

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
        print(f"ERREUR lors du traitement de {pdf_file.name} :")
        traceback.print_exc()

if not all_markdown.strip():
    print("ERREUR : aucun contenu markdown genere")
    sys.exit(1)

with open(output_file, "w", encoding="utf-8") as file:
    file.write(all_markdown)

print("TERMINE")
