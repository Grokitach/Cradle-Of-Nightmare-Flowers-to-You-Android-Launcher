#==============================================================================
# Text size - CoN Android Port (original implementation, GPL-2.0)
#------------------------------------------------------------------------------
# Scales the game's default font (19 px) to 110 % or 120 %, chosen in the
# Android side menu (the launcher writes the value to ../text_scale.txt and
# the game picks it up within half a second, no restart needed).
#
# Only text drawn at the default size grows; text with its own size (popups,
# boss HP, title marquee, ...) and text baked into pictures are unchanged.
# Lines stay 24 px high, which is why the scale is capped at 120 %.
#
# The English dialogue was broken into lines by hand to fit the message box
# at 19 px, so at larger sizes:
#   - lines that were broken only because they were full are re-joined,
#   - dialogue is word-wrapped to the box, continuing on a new page if needed,
#   - tutorial boxes (scrolling text) and item / skill descriptions are
#     word-wrapped too; a description that would not fit its 4-line box at
#     the larger size is drawn at the original size.
#   - the level ("ALOL") keeps its original layout, so the number does not
#     run under the HP / MP bars in the menu and skill screens.
#==============================================================================
module TextScale
  BASE = Font.default_size
  FILE = "../text_scale.txt"
  ALLOWED = [100, 110, 120]
  @scale = 100
  @mtime = nil
  @tick = 0

  def self.active?
    @scale > 100
  end

  def self.poll(force = false)
    @tick += 1
    return unless force || @tick % 30 == 0
    mtime = File.mtime(FILE) rescue nil
    return if !force && mtime == @mtime
    @mtime = mtime
    value = (File.read(FILE).to_i rescue 100)
    @scale = ALLOWED.include?(value) ? value : 100
    Font.default_size = (BASE * @scale / 100.0).round
  end

  # Width of a source line at the original size, escape codes removed.
  def self.base_width(line)
    @bitmap ||= Bitmap.new(1, 1)
    @bitmap.font.name = Font.default_name
    @bitmap.font.size = BASE
    plain = line.gsub(/\\[A-Za-z]+\[[^\]]*\]|\\./, "")
    @bitmap.text_size(plain).width
  end

  # Joins hand-made line breaks that were only there because the line was
  # full at the original size (lines wider than 75 % of +limit+).
  def self.reflow(lines, limit)
    out = ""
    lines.each_with_index do |line, i|
      out << line
      nxt = lines[i + 1]
      next unless nxt
      soft = !nxt.strip.empty? && !line.strip.empty? &&
             base_width(line) > limit * 0.75
      out << (soft ? (line.end_with?(" ") ? "" : " ") : "\n")
    end
    out
  end

  # Width of a word of converted text (escape codes use "\e"), as drawn by
  # the window's current font. Icons are 24 px wide.
  def self.word_width(window, word)
    icons = word.scan(/\eI\[\d+\]/i).size
    plain = word.gsub(/\e[A-Za-z]+\[[^\]]*\]|\e./, "")
    window.text_size(plain).width + icons * 24
  end

  # Inserts line breaks so that no line of converted text is wider than
  # +width+ (used for windows that draw a whole text block at once).
  def self.wrap(window, text, width)
    space = window.text_size(" ").width
    lines = []
    text.split("\n", -1).each do |line|
      cur = nil
      cur_w = 0
      line.split(" ", -1).each do |word|
        w = word_width(window, word)
        if cur.nil?
          cur, cur_w = word, w
        elsif cur_w + space + w > width
          lines << cur
          cur, cur_w = word, w
        else
          cur << " " << word
          cur_w += space + w
        end
      end
      lines << (cur || "")
    end
    lines.join("\n")
  end
end

TextScale.poll(true)

class Scene_Base
  alias text_scale_update update
  def update
    TextScale.poll
    text_scale_update
  end
end

class Game_Message
  alias text_scale_all_text all_text
  def all_text
    return text_scale_all_text unless TextScale.active?
    limit = Graphics.width - 28 - (face_name.empty? || scroll_mode ? 0 : 112)
    TextScale.reflow(@texts, limit) + "\n"
  end
end

# Item / skill descriptions (the game's 4-line help box, script 383).
class Window_Help
  alias text_scale_refresh refresh
  def refresh
    return text_scale_refresh unless TextScale.active? && @text.is_a?(String)
    contents.clear
    width = contents_width - 8
    source = TextScale.reflow(@text.split("\n", -1), width)
    reset_font_settings
    text = TextScale.wrap(self, convert_escape_characters(source), width)
    if text.count("\n") + 1 > contents_height / line_height
      # Too long at the larger size: keep the original size for this one.
      saved = Font.default_size
      Font.default_size = TextScale::BASE
      reset_font_settings
      text = TextScale.wrap(self, convert_escape_characters(source), width)
      draw_text_ex(4, 0, text)
      Font.default_size = saved
      reset_font_settings
    else
      draw_text_ex(4, 0, text)
    end
  end
end

# Tutorials and other "scrolling text" boxes draw the whole text at once and
# size their contents from its line count, so wrap the text beforehand.
class Window_ScrollText
  alias text_scale_start_message start_message
  def start_message
    text_scale_start_message
    return unless TextScale.active?
    reset_font_settings
    @text = TextScale.wrap(self, convert_escape_characters(@text), contents_width - 8)
    refresh
  end
end

class Window_Message
  alias text_scale_process_character process_character
  def process_character(c, text, pos)
    if c == " " && TextScale.active? && pos[:x] > pos[:new_x]
      # The next word, measured without its colour / icon codes.
      word = text[/\A[^ \n]*/] || ""
      width = text_size(" ").width + TextScale.word_width(self, word)
      if pos[:x] + width > contents.width
        process_new_line(text, pos)
        return
      end
    end
    text_scale_process_character(c, text, pos)
  end
end

# The limit-break script (242) sizes the level box from the text width
# ("ALOL 300"), so at a larger font the right-aligned number moves right and
# ends up under the HP / MP bars (main menu and skill screen, which put them
# 120 px to the right). Lay it out with the original font size instead: the
# number ends where it did at 100 %.
if defined?(YEA::LIMIT) && Window_Base.method_defined?(:draw_actor_level)
  class Window_Base
    def text_scale_level_layout
      size = contents.font.size
      contents.font.size = TextScale::BASE
      dw = text_size(Vocab::level_a + YEA::LIMIT::LEVEL_MAX.to_s).width
      cx = text_size(Vocab::level_a).width
      contents.font.size = size
      [dw, cx]
    end

    alias text_scale_draw_actor_level draw_actor_level
    def draw_actor_level(actor, dx, dy)
      return text_scale_draw_actor_level(actor, dx, dy) unless TextScale.active?
      dw, cx = text_scale_level_layout
      change_color(system_color)
      draw_text(dx, dy, dw, line_height, Vocab::level_a)
      change_color(normal_color)
      draw_text(dx + cx, dy, dw, line_height, actor.level.group, 2)
    end
  end

  # The menu's EXP script (307) aliased the limit-break version directly.
  if Window_MenuStatus.method_defined?(:draw_actor_level_easy_exp_info)
    class Window_MenuStatus
      alias text_scale_level_easy_exp draw_actor_level_easy_exp_info
      def draw_actor_level_easy_exp_info(actor, x, y)
        return text_scale_level_easy_exp(actor, x, y) unless TextScale.active?
        Window_Base.instance_method(:draw_actor_level).bind(self).call(actor, x, y)
      end
    end
  end
end
