# mdview demo

A small document for the M1 terminal viewer. It exercises headings, outline and
search navigation, inline styles, lists, quotes, code, aligned tables, task
lists, Unicode grapheme clusters and links.

## Heading level 2

### Heading level 3

#### Heading level 4

##### Heading level 5

###### Heading level 6

This paragraph has **bold text**, *italic text*, ***bold italic***,
`inline code`, ~~strikethrough~~, an escaped \*star\*, and a
[link to CommonMark](https://commonmark.org "CommonMark").

> A blockquote can contain **inline styles** and
> multiple lines. Nested quotes are also possible.
>
> > This is a nested quote.

## Lists

- First bullet
- Second bullet with a long line that should wrap at the selected reading
  width without losing its hanging indentation.
  - Nested bullet
  - Another nested bullet
- [x] Completed task
- [ ] Pending task

1. First ordered item
2. Second ordered item
   1. Nested ordered item
   2. Another nested ordered item

## Code

```java
public final class Hello {
    public static void main(String[] args) {
        System.out.println("hello, mdview");
        System.out.println("this line is intentionally long so horizontal scrolling can be tested");
    }
}
```

Some inline code: `System.out.println("wide")`.

## GFM table

| Feature | Status | Notes |
| :--- | :---: | ---: |
| Headings | working | levels 1–6 |
| Outline | working | press t |
| Search | working | press / then n |
| Links | working | press o; OSC 8 display |
| Folding | working | f, or Space in outline |
| Tables | working | left, center, right |
| Selection | working | OSC 52 copy |

## Unicode

CJK: 你好世界 こんにちは 안녕하세요

Emoji: 🚀 ✅ 🎉 👨‍👩‍👧‍👦 🇺🇸 👍🏽 1️⃣

Combining marks: e\u0301 a\u0308

## Footnote

A sentence with a footnote reference.[^note]

[^note]: Footnote text is rendered in place.

---

The end.
