#!/usr/bin/env python3

from html.parser import HTMLParser
from pathlib import Path
from urllib.parse import unquote, urljoin, urlsplit
import sys
from typing import Dict, List, Optional, Set, Tuple


ROOT = Path(__file__).resolve().parents[2]
SITE = ROOT / "docs" / "_site"
BASE_URL = "/drizzql"


class LinkParser(HTMLParser):
    def __init__(self) -> None:
        super().__init__()
        self.links: List[Tuple[str, str]] = []
        self.ids: Set[str] = set()

    def handle_starttag(
        self, tag: str, attrs: List[Tuple[str, Optional[str]]]
    ) -> None:
        values = dict(attrs)
        element_id = values.get("id")
        if element_id:
            self.ids.add(element_id)
        for name in ("href", "src"):
            value = values.get(name)
            if value:
                self.links.append((name, value))


def file_for_url(url: str) -> Optional[Path]:
    parts = urlsplit(url)
    path = unquote(parts.path)
    if path.startswith(BASE_URL):
        path = path[len(BASE_URL) :]
    elif path.startswith("/"):
        return None
    if not path or path.endswith("/"):
        path = path.rstrip("/") + "/index.html"
    candidate = SITE.joinpath(path.lstrip("/"))
    if candidate.is_dir():
        candidate = candidate / "index.html"
    if candidate.suffix == "":
        with_index = candidate / "index.html"
        if with_index.exists():
            candidate = with_index
    return candidate


def parse(path: Path) -> Tuple[LinkParser, str]:
    parser = LinkParser()
    parser.feed(path.read_text(encoding="utf-8"))
    relative = path.relative_to(SITE).as_posix()
    page_url = "/" + relative
    if relative.endswith("index.html"):
        page_url = "/" + relative[: -len("index.html")]
    return parser, BASE_URL + page_url


def main() -> int:
    if not SITE.exists():
        print(f"Missing generated site: {SITE}", file=sys.stderr)
        return 1

    pages: Dict[Path, LinkParser] = {}
    for path in SITE.rglob("*.html"):
        pages[path.resolve()] = parse(path)[0]

    failures: List[str] = []
    checked = 0
    for path, parser in pages.items():
        _, page_url = parse(path)
        for attribute, link in parser.links:
            if link.startswith(("mailto:", "tel:", "javascript:", "data:")):
                continue
            absolute = urljoin(page_url, link)
            parts = urlsplit(absolute)
            if parts.scheme and parts.scheme not in ("http", "https"):
                continue
            if parts.netloc and not absolute.startswith("http://127.0.0.1"):
                continue

            target = file_for_url(parts.path)
            if target is None:
                continue
            checked += 1
            if not target.exists():
                failures.append(f"{path.relative_to(SITE)}: missing {link}")
                continue
            if parts.fragment and target.suffix == ".html":
                target_parser = pages.get(target.resolve())
                if target_parser is None and target.exists():
                    target_parser = parse(target)[0]
                    pages[target.resolve()] = target_parser
                if target_parser and parts.fragment not in target_parser.ids:
                    failures.append(
                        f"{path.relative_to(SITE)}: missing fragment {parts.fragment!r} in {link}"
                    )

    if failures:
        print("\n".join(failures), file=sys.stderr)
        return 1
    print(f"Validated {checked} internal links across {len(pages)} generated pages.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
