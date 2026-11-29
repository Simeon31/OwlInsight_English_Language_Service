# OwlInsight_English_Language_Service
A RAG configuration for English texts analysis

Scanned grammar PDFs are processed with Tesseract OCR. When running outside the
provided Docker image on Ubuntu/WSL, install it with
`sudo apt-get install tesseract-ocr tesseract-ocr-eng`. On Windows, install
Tesseract OCR and add its installation directory to `PATH`, or set
`TESSERACT_COMMAND` to the full path of `tesseract.exe`. Restart the terminal or
IDE after changing `PATH`.
