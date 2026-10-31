#!/usr/bin/env python3
"""Render Markdown files under docs/ to HTML. The HTML is not packed into the JAR."""

import html
import sys
from pathlib import Path


def inline(text):
    return html.escape(text, quote=False)


def render_markdown(text):
    lines = text.splitlines()
    out = []
    paragraph = []
    in_code = False
    in_list = False

    def flush_paragraph():
        nonlocal paragraph
        if paragraph:
            out.append("<p>" + inline(" ".join(paragraph)) + "</p>")
            paragraph = []

    def close_list():
        nonlocal in_list
        if in_list:
            out.append("</ul>")
            in_list = False

    for line in lines:
        if line.startswith("```"):
            flush_paragraph()
            close_list()
            if in_code:
                out.append("</code></pre>")
                in_code = False
            else:
                out.append("<pre><code>")
                in_code = True
            continue
        if in_code:
            out.append(html.escape(line))
            continue
        if not line.strip():
            flush_paragraph()
            close_list()
            continue
        if line.startswith("#"):
            flush_paragraph()
            close_list()
            level = len(line) - len(line.lstrip("#"))
            level = min(max(level, 1), 6)
            title = line[level:].strip()
            out.append(f"<h{level}>{inline(title)}</h{level}>")
            continue
        if line.startswith("- "):
            flush_paragraph()
            if not in_list:
                out.append("<ul>")
                in_list = True
            out.append("<li>" + inline(line[2:].strip()) + "</li>")
            continue
        paragraph.append(line.strip())

    flush_paragraph()
    close_list()
    if in_code:
        out.append("</code></pre>")
    return "\n".join(out)


def page(title, body):
    safe_title = inline(title)
    return (
        "<!DOCTYPE html>\n"
        '<html lang="en">\n'
        "<head>\n"
        '<meta charset="utf-8">\n'
        f"<title>{safe_title}</title>\n"
        "</head>\n"
        "<body>\n"
        f"{body}\n"
        "</body>\n"
        "</html>\n"
    )


def title_of(markdown, fallback):
    for line in markdown.splitlines():
        if line.startswith("# "):
            return line[2:].strip()
    return fallback


def render_tree(source, dest):
    source = Path(source)
    dest = Path(dest)
    if not source.is_dir():
        print(f"docs: {source} is missing; nothing to render.", file=sys.stderr)
        return 0
    markdown_files = sorted(path for path in source.rglob("*.md") if path.is_file())
    if not markdown_files:
        print(f"docs: no Markdown files in {source}.", file=sys.stderr)
        return 0
    written = []
    for path in markdown_files:
        relative = path.relative_to(source).with_suffix(".html")
        target = dest / relative
        target.parent.mkdir(parents=True, exist_ok=True)
        markdown = path.read_text(encoding="utf-8")
        title = title_of(markdown, path.stem)
        target.write_text(page(title, render_markdown(markdown)), encoding="utf-8")
        written.append(relative)
    if Path("index.html") not in written:
        items = "\n".join(f'<li><a href="{html.escape(str(name))}">{html.escape(str(name))}</a></li>' for name in written)
        index = dest / "index.html"
        index.parent.mkdir(parents=True, exist_ok=True)
        index.write_text(page("Documentation", "<ul>\n" + items + "\n</ul>"), encoding="utf-8")
        written.append(Path("index.html"))
    print(f"docs: rendered {len(written)} HTML files in {dest}")
    return 0


def main(argv):
    source = argv[1] if len(argv) > 1 else "docs"
    dest = argv[2] if len(argv) > 2 else "build/docs"
    return render_tree(source, dest)


if __name__ == "__main__":
    sys.exit(main(sys.argv))
