#!/system/bin/sh
# Jarn: copy ES-DE's downloaded themes where Jarn can read them.
[ -d /sdcard/Android/data/org.es_de.frontend/files/themes ] || echo "No ES-DE downloads found. Nothing to copy."
mkdir -p /sdcard/ES-DE/themes
setsid sh -c 'for theme in /sdcard/Android/data/org.es_de.frontend/files/themes/*; do [ -f "$theme/capabilities.xml" ] && cp -R "$theme" /sdcard/ES-DE/themes/ && echo "Copied ${theme##*/}"; done; echo "Done"' > /sdcard/ES-DE/jarn-copy-log.txt 2>&1 &
echo "The copy keeps going in the background. Come back in a few minutes, then open Import from ES-DE in Jarn."
