#!/system/bin/sh
# Jarn: copy ES-DE's downloaded themes where Jarn can read them.
set -e
ONLY=""
FROM=/sdcard/Android/data/org.es_de.frontend/files/themes
TO=/sdcard/ES-DE/themes
if [ ! -d "$FROM" ]; then
  echo "No ES-DE downloads found. Nothing to copy."
  exit 0
fi
if [ -n "$ONLY" ] && [ ! -f "$FROM/$ONLY/capabilities.xml" ]; then
  echo "No theme called $ONLY in ES-DE's downloads. Nothing to copy."
  exit 0
fi
mkdir -p "$TO"
for folder in "$FROM"/*; do
  [ -f "$folder/capabilities.xml" ] || continue
  [ -z "$ONLY" ] || [ "${folder##*/}" = "$ONLY" ] || continue
  cp -R "$folder" "$TO"
  echo "Copied ${folder##*/}"
done
echo "Done. Go back to Jarn, Import from ES-DE."
