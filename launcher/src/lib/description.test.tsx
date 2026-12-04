import { renderToStaticMarkup } from "react-dom/server";
import { describe, expect, test } from "vitest";
import { DescriptionTree } from "@/components/project/Description";
import { isModrinthImage, modrinthLink } from "./description-policy";
import { isTooCostly, parseDescription } from "./description-tree";

/** What a hostile or merely messy author's page turns into. */
const render = (body: string) => {
  const tree = parseDescription(body);
  if (tree === null) throw new Error("refused");
  return renderToStaticMarkup(<DescriptionTree tree={tree} onOpenLink={() => undefined} />);
};

describe("a project's description", () => {
  test("keeps the formatting authors use, in Markdown and HTML", () => {
    const html = render("## Rendimiento\n\n- uno\n\n<center><b>centrado</b></center>\n\n| a |\n|---|\n| 1 |");

    expect(html).toContain("<h2>Rendimiento</h2>");
    expect(html).toContain("<li>uno</li>");
    expect(html).toContain("<center><b>centrado</b></center>");
    expect(html).toContain("<td>1</td>");
  });

  test("drops what runs, embeds or restyles, with its content", () => {
    const html = render(
      [
        "<script>alert(1)</script>",
        "<style>body { display: none }</style>",
        '<iframe src="https://www.youtube.com/embed/x">frame</iframe>',
        '<div style="position:fixed" class="inset-0" onclick="alert(2)">texto</div>',
        '<img src="https://cdn.modrinth.com/a.png" onerror="alert(3)">',
        '<form action="https://evil.example"><button>Iniciar sesión</button></form>',
      ].join("\n\n"),
    );

    for (const gone of ["<script", "<style", "<iframe", "<form", "<button", "alert(", "display: none", "frame<"]) {
      expect(html).not.toContain(gone);
    }
    expect(html).not.toMatch(/\son\w+=/);
    // Past the launcher's own wrapper, the author's elements carry neither style nor class.
    expect(html.slice(html.indexOf(">") + 1)).not.toMatch(/<\w+[^>]*\s(style|class)=/);
    expect(html).toContain("texto");
  });

  test("loads pictures only from Modrinth's file server and names the others", () => {
    const html = render(
      [
        "![logo](https://cdn.modrinth.com/data/a/logo.png)",
        '<img src="https://i.ibb.co/x.png" alt="banner">',
        "![](https://cdn.modrinth.com.evil.example/x.png)",
        '<picture><source srcset="https://evil.example/y.png"><img src="https://evil.example/z.png"></picture>',
      ].join("\n\n"),
    );

    expect(html.match(/<img /g)).toHaveLength(1);
    expect(html).toMatch(/referrerpolicy="no-referrer"/i);
    expect(html).toContain("Imagen externa: banner");
    expect(html).not.toContain("<source");
    expect(html).not.toContain('src="https://i.ibb.co');
    expect(html).not.toContain('src="https://evil.example');
  });

  test("leaves no link that could take the window elsewhere", () => {
    const html = render(
      [
        "[Modrinth](https://modrinth.com/mod/sodium)",
        "[fuera](https://evil.example/login)",
        '<a href="javascript:alert(1)">js</a>',
        "https://auto.example/linked",
        '<map name="m"><area href="https://evil.example"></map>',
      ].join("\n\n"),
    );

    expect(html).not.toContain("<a ");
    expect(html).not.toContain("<area");
    expect(html).not.toContain("href=");
    expect(html).not.toContain("javascript:");
    // Only the Modrinth one can be pressed; the others say where they point.
    expect(html.match(/<button /g)).toHaveLength(1);
    expect(html).toContain('title="https://evil.example/login"');
  });
});

describe("an author's attributes", () => {
  test("cannot take the keyboard", () => {
    const html = render('<div tabindex="1" accesskey="m">texto</div>');

    expect(html).not.toMatch(/tabindex|accesskey/i);
  });
});

describe("a description built to break the window", () => {
  test("is refused instead of blowing the stack or the page", { timeout: 60_000 }, () => {
    for (const body of [
      `${">".repeat(3000)} a`,
      `${"- ".repeat(3000)}a`,
      "<div>".repeat(3000),
      "<b>".repeat(3000) + "<p>x".repeat(3000),
      "x\n\n".repeat(15000),
    ]) {
      expect(parseDescription(body), body.slice(0, 20)).toBeNull();
    }
  });

  test("is not even parsed when a table would multiply it", () => {
    const wide = (n: number) => `${"|a".repeat(n)}|\n${"|-".repeat(n)}|\n${"b\n".repeat(n)}`;

    expect(isTooCostly(wide(400))).toBe(true);
    expect(isTooCostly(wide(16600))).toBe(true);
    expect(isTooCostly(wide(8))).toBe(false);
    expect(isTooCostly("texto\n".repeat(2000))).toBe(false);
  });

  test("leaves ordinary long descriptions alone", () => {
    const body = "## Titulo\n\n- **uno** [dos](https://modrinth.com/mod/x)\n\n".repeat(150);

    expect(parseDescription(body)).not.toBeNull();
  });
});

describe("what the window may reach", () => {
  test("knows Modrinth's own addresses from look-alikes", () => {
    expect(modrinthLink("https://modrinth.com/mod/sodium")).toBe("https://modrinth.com/mod/sodium");
    for (const url of [
      "http://modrinth.com/x",
      "https://modrinth.com.evil.example/x",
      "https://evil.example/https://modrinth.com/",
      "https://user@modrinth.com.evil.example/",
      "https://modrinth.com:8443/x",
      "https://user:secret@modrinth.com/x",
      "https://modrinth.com/.../x",
      "https://modrinth.com/..%2f..%2fWindows",
      "https://modrinth.com/a b",
      "https://modrinth.com/C:/Windows",
      "/relative",
      undefined,
    ]) {
      expect(modrinthLink(url), String(url)).toBeNull();
    }
  });

  test("never hands on the author's own text, only an address rebuilt from it", () => {
    const up = "../".repeat(30);
    for (const url of [
      `https://modrinth.com/${up}Windows/System32`,
      `https://modrinth.com/#/${up}Users`,
      `https://modrinth.com/?x=/${up}Windows/System32/calc.exe`,
      `https://modrinth.com\\${"..\\".repeat(30)}Windows`,
    ]) {
      const opened = modrinthLink(url);
      expect(opened, url).toMatch(/^https:\/\/modrinth\.com\/[A-Za-z0-9_+./-]*$/);
      expect(opened, url).not.toContain("..");
    }
  });

  test("loads pictures from the file server alone", () => {
    expect(isModrinthImage("https://cdn.modrinth.com/data/a.png")).toBe(true);
    expect(isModrinthImage("https://modrinth.com/data/a.png")).toBe(false);
    expect(isModrinthImage("data:image/png;base64,AAAA")).toBe(false);
  });
});
