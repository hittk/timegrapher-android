#!/bin/bash
# Run this from inside the timegrapher-android folder
# after creating the repo at github.com/hittk/timegrapher-android

git init && \
git add . && \
git commit -m "Initial commit — KARGATHRA & Co Timegrapher" && \
git branch -M main && \
git remote add origin https://github.com/hittk/timegrapher-android.git && \
git push -u origin main

echo ""
echo "Done! Now go to:"
echo "https://github.com/hittk/timegrapher-android/actions"
echo "Watch the build — APK ready in ~4 minutes."
