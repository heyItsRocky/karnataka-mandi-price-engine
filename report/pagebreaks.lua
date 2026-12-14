-- Start these sections on a new page in DOCX output.
-- Usage: pandoc report/Report_Draft.md --lua-filter report/pagebreaks.lua -o report/Report_Draft.docx
-- Ignored by every other output format, so the Markdown source stays renderer-neutral.

local page_break_before = {
  ["Certificate"] = true,
  ["Acknowledgement"] = true,
  ["Table of Contents"] = true,
  ["Abstract"] = true,
}

function Header(el)
  local title = pandoc.utils.stringify(el.content)
  if page_break_before[title] then
    local br = pandoc.RawBlock("openxml", '<w:p><w:r><w:br w:type="page"/></w:r></w:p>')
    return { br, el }
  end
end
