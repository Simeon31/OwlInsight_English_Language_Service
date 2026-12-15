# OwlInsight_English_Language_Service
A RAG configuration for English texts analysis

The grammar book is *College ESL Writers: Applied Grammar and Composing Strategies for Success* by Barbara Hall
and Elizabeth Wallace ([source](https://oer.galileo.usg.edu/english-textbooks/14)), licensed under
[CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/): non-commercial use only, with credit. The
service leaves out its exercises and shows short excerpts with that credit.

After changing the book, start the service once with `RAG_INGEST_ON_STARTUP=true` to index it. Until then,
suggestions have no book excerpts.

This book needs no OCR. Scanned grammar PDFs are processed with Tesseract OCR. When running outside the
provided Docker image on Ubuntu/WSL, install it with
`sudo apt-get install tesseract-ocr tesseract-ocr-eng`. On Windows, install
Tesseract OCR and add its installation directory to `PATH`, or set
`TESSERACT_COMMAND` to the full path of `tesseract.exe`. Restart the terminal or
IDE after changing `PATH`.
