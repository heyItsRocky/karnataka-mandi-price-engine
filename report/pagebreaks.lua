-- Start these sections on a new page in DOCX and PDF output.
-- Usage:
--   pandoc report/Report_Draft.md --lua-filter report/pagebreaks.lua -o report/Report_Draft.docx
--   pandoc report/Report_Draft.md --lua-filter report/pagebreaks.lua --pdf-engine=typst -o report/Report_Draft.pdf
-- Ignored by every other output format, so the Markdown source stays renderer-neutral.

local page_break_before = {
  ["Certificate"] = true,
  ["Acknowledgement"] = true,
  ["Table of Contents"] = true,
  ["Abstract"] = true,
}

local break_for = {
  docx = '<w:p><w:r><w:br w:type="page"/></w:r></w:p>',
  typst = "#pagebreak()",
}

function Header(el)
  local source = break_for[FORMAT]
  if source and page_break_before[pandoc.utils.stringify(el.content)] then
    return { pandoc.RawBlock(FORMAT, source), el }
  end
end
