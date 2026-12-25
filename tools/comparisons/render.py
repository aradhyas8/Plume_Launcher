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
DATE = "2026-12-09"
DATE_TEXT = "9 December 2026"


def link(url, label, accessible_label=None):
    if urlsplit(url).scheme != "https":
        raise ValueError(f"Expected an HTTPS source: {url}")
    aria = f' aria-label="{escape(accessible_label)}"' if accessible_label else ""
    return f'<a href="{escape(url)}"{aria}>{escape(label)}</a>'


def render(page, related):
    name = page["name"]
    headline = f"Plume vs {name}"
    plume_screen = page["screens"]["plume"]
    rival_screen = page["screens"]["rival"]
    image_path = plume_screen["src"]
    image_alt = plume_screen.get("ogAlt", plume_screen["alt"])
    url = f"{BASE}/{page['slug']}/"
    metadata = {
        "@context": "https://schema.org",
        "@graph": [
            {
                "@type": "Article",
                "headline": headline,
                "description": page["description"],
                "image": f"{BASE}/{image_path}",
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
        rows.append(
            f'            <tr role="row"><th scope="row" role="rowheader">{escape(row["feature"])}</th>'
            f'<td role="cell"><span class="comparison-cell-name" aria-hidden="true">Plume</span>{escape(row["plume"])}</td>'
            f'<td role="cell"><span class="comparison-cell-name" aria-hidden="true">{escape(name)}</span>{escape(row["rival"])}</td></tr>'
        )
    sections = []
    for section in page["sections"]:
        parts = [f'      <section class="comparison-detail"><h2>{escape(section["heading"])}</h2>']
        parts.extend(f"        <p>{escape(paragraph)}</p>" for paragraph in section["paragraphs"])
        parts.append("      </section>")
        sections.append("\n".join(parts))
    sources = "\n".join(
        f'          <li>{link(source["url"], source["label"])}</li>' for source in page["sources"]
    )
    links = "\n".join(
        f'<li><a href="../{other["slug"]}/">Plume vs {escape(other["name"])}</a></li>'
        for other in related
        if other["slug"] != page["slug"]
    )
    rival_dims = ""
    if "width" in rival_screen:
        rival_dims = f' width="{rival_screen["width"]}" height="{rival_screen["height"]}"'
    rival_media_class = ""
    if rival_screen.get("mediaClass"):
        rival_media_class = f' {rival_screen["mediaClass"]}'
    return TEMPLATE.substitute(
        title=escape(page["title"]),
        headline=escape(headline),
        name=escape(name),
        description=escape(page["description"]),
        intro=escape(page["intro"]),
        plume_fit=escape(page["plumeFit"]),
        rival_fit=escape(page["rivalFit"]),
        price_plume=escape(page["price"]["plume"]),
        price_rival=escape(page["price"]["rival"]),
        price_note=escape(page["price"]["note"]),
        plume_src=image_path,
        plume_width=plume_screen["width"],
        plume_height=plume_screen["height"],
        plume_alt=escape(plume_screen["alt"]),
        plume_note=escape(plume_screen["note"]),
        rival_src=escape(rival_screen["src"]),
        rival_alt=escape(rival_screen["alt"]),
        rival_note=escape(rival_screen["note"]),
        rival_dims=rival_dims,
        rival_media_class=rival_media_class,
        image_path=image_path,
        image_alt=escape(image_alt),
        rows="\n".join(rows),
        sections="\n".join(sections),
        sources=sources,
        related=links,
        canonical=url,
        structured=json.dumps(metadata, ensure_ascii=False, indent=2).replace("<", "\\u003c"),
        date=DATE,
        date_text=DATE_TEXT,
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
