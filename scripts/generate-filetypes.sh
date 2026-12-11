#!/bin/bash

case "$1" in
  "completed")
    completed=1
    ;;
  "todo")
    completed=0
    ;;
  *)
    echo "Please select 'completed' or 'todo' to generate the list."
    exit 1
    ;;
esac

cat lib/ac-api/src/main/resources/file-type-magic.json |
  jq -r --arg completed $completed '.[] | . as $parent
             | { contentType: .contentType }, .auxTypes[]
             | select(($completed == "0" and .contentType == null and $parent.contentType == null)
                   or ($completed == "1" and (.contentType != null or $parent.contentType != null)))
             | "| \($parent.code) | \(.abbreviation // $parent.abbreviation // $parent.code) | \(.code // "---") | \(.description // $parent.description) |"'
