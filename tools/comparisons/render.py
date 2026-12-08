"""Render the static comparison pages. Run with --check to detect stale HTML."""

import argparse
import json
import re
from html import escape
from pathlib import Path
from string import Template
from urllib.parse import urlsplit

HERE = Path(__file__).resolve().parent
DOCS = HERE.parents[1] / "docs"
BASE = "https://plumelauncher.xyz"
TEMPLATE = Template((HERE / "page.html").read_text(encoding="utf-8-sig"))
DATE = "2026-12-08"


def link(url, label):
    if urlsplit(url).scheme != "https":
        raise ValueError(f"Expected an HTTPS source: {url}")
    return f'<a href="{escape(url)}">{escape(label)}</a>'


def render(page, related):
    name = page["name"]
    headline = f"Plume vs {name}"
    url = f"{BASE}/{page['slug']}/"
    metadata = {
        "@context": "https://schema.org",
        "@graph": [
            {
                "@type": "Article",
                "headline": headline,
                "description": page["description"],
                "image": f"{BASE}/home-light.webp",
                "author": {"@type": "Organization", "name": "Plume Launcher", "url": BASE + "/"},
                "mainEntityOfPage": url,
                "inLanguage": "en",
                "dateModified": DATE,
            },
            {
                "@type": "BreadcrumbList",
                "itemListElement": [
                    {"@type": "ListItem", "position": 1, "name": "Plume", "item": BASE + "/"},
                    {"@type": "ListItem", "position": 2, "name": headline, "item": url},
                ],
            },
        ],
    }
    rows = []
    for row in page["rows"]:
        source = ""
        if row.get("source"):
            source = " " + link(row["source"], f"{name} source for {row['feature'].lower()}")
        rows.append(
            f"            <tr><th scope=\"row\">{escape(row['feature'])}</th>"
            f"<td>{escape(row['plume'])}</td><td>{escape(row['rival'])}{source}</td></tr>"
        )
    sections = []
    for section in page["sections"]:
        parts = [f"      <section><h2>{escape(section['heading'])}</h2>"]
        parts.extend(f"        <p>{escape(paragraph)}</p>" for paragraph in section["paragraphs"])
        parts.append("      </section>")
        sections.append("\n".join(parts))
    sources = "\n".join(
        f"          <li>{link(source['url'], source['label'])}</li>" for source in page["sources"]
    )
    links = "\n".join(
        f'<li><a href="../{other["slug"]}/">Plume vs {escape(other["name"])}</a></li>'
        for other in related
        if other["slug"] != page["slug"]
    )
    return TEMPLATE.substitute(
        title=escape(page["title"]),
        headline=escape(headline),
        name=escape(name),
        description=escape(page["description"]),
        intro=escape(page["intro"]),
        plume_fit=escape(page["plumeFit"]),
        rival_fit=escape(page["rivalFit"]),
        rival_screenshots=link(page["screenshotUrl"], f"View official {name} screenshots"),
        rows="\n".join(rows),
        sections="\n".join(sections),
        sources=sources,
        related=links,
        canonical=url,
        structured=json.dumps(metadata, ensure_ascii=False, indent=2).replace("<", "\\u003c"),
        date=DATE,
    )


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    pages = []
    for path in sorted(HERE.glob("plume-vs-*.json")):
        page = json.loads(path.read_text(encoding="utf-8-sig"))
        if page["slug"] != path.stem or not re.fullmatch(r"plume-vs-[a-z0-9-]+", path.stem):
            raise ValueError(f"Invalid comparison slug for {path.name}")
        pages.append(page)
    stale = []
    for page in pages:
        output = DOCS / page["slug"] / "index.html"
        expected = render(page, pages)
        if args.check:
            if not output.is_file() or output.read_text(encoding="utf-8") != expected:
                stale.append(str(output.relative_to(DOCS)))
        else:
            output.parent.mkdir(parents=True, exist_ok=True)
            output.write_text(expected, encoding="utf-8", newline="\n")
    if stale:
        parser.exit(1, "Regenerate comparison pages: " + ", ".join(stale) + "\n")


if __name__ == "__main__":
    main()
