#!/usr/bin/env python3
"""Render Markdown files under docs/ to HTML. The HTML is not packed into the JAR."""

import html
import re
import sys
from pathlib import Path

LINK_OR_CODE = re.compile(r"\[([^\]]+)\]\(([^)\s]+)\)|`([^`]+)`")
LIST_ITEM = re.compile(r"^(\s*)([-*]|\d+\.)\s+(.*)$")
BOLD = re.compile(r"\*\*([^*]+)\*\*|__([^_]+)__")
ITALIC = re.compile(r"(?<!\*)\*([^*]+)\*(?!\*)|(?<!_)_([^_]+)_(?!_)")


def rewrite_href(url):
    url = url.strip()
    if "://" in url or url.startswith("mailto:") or url.startswith("#"):
        return url
    path, sep, fragment = url.partition("#")
    if path.endswith(".md"):
        path = path[:-3] + ".html"
    return path + sep + fragment


def emphasis(escaped):
    def strong(match):
        inner = match.group(1) if match.group(1) is not None else match.group(2)
        return "<strong>" + inner + "</strong>"

    def em(match):
        inner = match.group(1) if match.group(1) is not None else match.group(2)
        return "<em>" + inner + "</em>"

    return ITALIC.sub(em, BOLD.sub(strong, escaped))


def inline(text):
    pieces = []
    pos = 0
    for match in LINK_OR_CODE.finditer(text):
        pieces.append(emphasis(html.escape(text[pos:match.start()], quote=False)))
        if match.group(1) is not None:
            label = emphasis(html.escape(match.group(1), quote=False))
            href = html.escape(rewrite_href(match.group(2)), quote=True)
            pieces.append(f'<a href="{href}">{label}</a>')
        else:
            pieces.append("<code>" + html.escape(match.group(3), quote=False) + "</code>")
        pos = match.end()
    pieces.append(emphasis(html.escape(text[pos:], quote=False)))
    return "".join(pieces)


def render_markdown(text):
    lines = text.splitlines()
    out = []
    paragraph = []
    in_code = False
    lists = []

    def flush_paragraph():
        nonlocal paragraph
        if paragraph:
            out.append("<p>" + inline(" ".join(paragraph)) + "</p>")
            paragraph = []

    def close_lists():
        while lists:
            out.append(f"</{lists.pop()[1]}>")

    def close_deeper_than(indent):
        while lists and lists[-1][0] > indent:
            out.append(f"</{lists.pop()[1]}>")

    def add_item(indent, tag, body):
        if lists and lists[-1][0] == indent and lists[-1][1] != tag:
            out.append(f"</{lists.pop()[1]}>")
        close_deeper_than(indent)
        if not lists or lists[-1][0] != indent or lists[-1][1] != tag:
            out.append(f"<{tag}>")
            lists.append((indent, tag))
        out.append("<li>" + inline(body) + "</li>")

    for line in lines:
        if line.startswith("```"):
            flush_paragraph()
            close_lists()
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
            close_lists()
            continue
        if line.startswith("#"):
            flush_paragraph()
            close_lists()
            level = len(line) - len(line.lstrip("#"))
            level = min(max(level, 1), 6)
            title = line[level:].strip()
            out.append(f"<h{level}>{inline(title)}</h{level}>")
            continue
        item = LIST_ITEM.match(line)
        if item:
            flush_paragraph()
            indent = len(item.group(1))
            tag = "ol" if item.group(2)[0].isdigit() else "ul"
            add_item(indent, tag, item.group(3).strip())
            continue
        if not paragraph:
            close_lists()
        paragraph.append(line.strip())

    flush_paragraph()
    close_lists()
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
