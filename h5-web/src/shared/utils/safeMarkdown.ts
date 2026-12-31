/**
 * 轻量安全 Markdown 解析器：输出结构化 Block / Inline AST，供 Vue 模板声明式渲染。
 * 全程零 HTML 拼接、零 v-html，从根源杜绝 XSS 注入风险。
 */

export type MdInlineToken =
  | { kind: 'text'; text: string }
  | { kind: 'strong'; text: string }
  | { kind: 'code'; text: string };

export type MdBlock =
  | { kind: 'heading'; level: 1 | 2 | 3; tokens: MdInlineToken[] }
  | { kind: 'paragraph'; tokens: MdInlineToken[] }
  | { kind: 'list'; ordered: boolean; items: MdInlineToken[][] };

const INLINE_PATTERN = /(\*\*([^*]+)\*\*|`([^`]+)`)/g;

function parseInline(raw: string): MdInlineToken[] {
  const tokens: MdInlineToken[] = [];
  let cursor = 0;
  INLINE_PATTERN.lastIndex = 0;
  let match: RegExpExecArray | null = INLINE_PATTERN.exec(raw);

  while (match !== null) {
    if (match.index > cursor) {
      tokens.push({ kind: 'text', text: raw.slice(cursor, match.index) });
    }
    if (match[2] !== undefined) {
      tokens.push({ kind: 'strong', text: match[2] });
    } else if (match[3] !== undefined) {
      tokens.push({ kind: 'code', text: match[3] });
    }
    cursor = match.index + match[0].length;
    match = INLINE_PATTERN.exec(raw);
  }

  if (cursor < raw.length) {
    tokens.push({ kind: 'text', text: raw.slice(cursor) });
  }

  return tokens.length > 0 ? tokens : [{ kind: 'text', text: raw }];
}

export function parseSafeMarkdown(markdown?: string | null): MdBlock[] {
  if (!markdown || typeof markdown !== 'string') return [];

  const lines = markdown.replace(/\r\n/g, '\n').replace(/\r/g, '\n').split('\n');
  const blocks: MdBlock[] = [];
  let listBuffer: { ordered: boolean; items: MdInlineToken[][] } | null = null;
  let paragraphLines: string[] = [];

  const flushParagraph = (): void => {
    if (paragraphLines.length === 0) return;
    const text = paragraphLines.join(' ').trim();
    if (text) {
      blocks.push({ kind: 'paragraph', tokens: parseInline(text) });
    }
    paragraphLines = [];
  };

  const flushList = (): void => {
    if (!listBuffer || listBuffer.items.length === 0) {
      listBuffer = null;
      return;
    }
    blocks.push({ kind: 'list', ordered: listBuffer.ordered, items: listBuffer.items });
    listBuffer = null;
  };

  for (const rawLine of lines) {
    const line = rawLine.trim();

    if (!line) {
      flushParagraph();
      flushList();
      continue;
    }

    const headingMatch = line.match(/^(#{1,3})\s+(.*)$/);
    if (headingMatch) {
      flushParagraph();
      flushList();
      const level = headingMatch[1].length as 1 | 2 | 3;
      blocks.push({ kind: 'heading', level, tokens: parseInline(headingMatch[2].trim()) });
      continue;
    }

    const ulMatch = line.match(/^[-*+]\s+(.*)$/);
    if (ulMatch) {
      flushParagraph();
      if (!listBuffer || listBuffer.ordered) {
        flushList();
        listBuffer = { ordered: false, items: [] };
      }
      listBuffer.items.push(parseInline(ulMatch[1].trim()));
      continue;
    }

    const olMatch = line.match(/^\d+[.)]\s+(.*)$/);
    if (olMatch) {
      flushParagraph();
      if (!listBuffer || !listBuffer.ordered) {
        flushList();
        listBuffer = { ordered: true, items: [] };
      }
      listBuffer.items.push(parseInline(olMatch[1].trim()));
      continue;
    }

    flushList();
    paragraphLines.push(line);
  }

  flushParagraph();
  flushList();

  return blocks;
}
