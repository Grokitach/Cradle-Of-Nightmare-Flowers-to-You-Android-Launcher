#==============================================================================
# Title screen version - CoN Android Port (original implementation, GPL-2.0)
#------------------------------------------------------------------------------
# The title bar image (Graphics/System/标题横条.png) has the PC key hints
# "F5 Fullscreen / F6 Window size / F9 Title" baked into its bottom bar.
# They do not apply on Android, so a copy of the image is used with that
# part covered by a clean piece of the same bar, and the port version drawn
# in its place. The game file itself is not modified.
#==============================================================================
module PortVersion
  FILE = "../port/VERSION_NAME"

  def self.text
    v = (File.read(FILE).strip rescue "")
    v.empty? ? "CON:FTY Android Port" : "CON:FTY Android Port v#{v}"
  end
end

if defined?(Window_Marquee)
  class Window_Marquee
    alias port_version_create_back_bitmap create_back_bitmap
    def create_back_bitmap
      port_version_create_back_bitmap
      src = @back_bitmap
      return unless @background == 3 && src && src.width == 667 && src.height == 487
      b = Bitmap.new(src.width, src.height)
      b.blt(0, 0, src, src.rect)
      # Bottom bar: same rows from the empty left part, over the key hints.
      b.blt(340, 420, src, Rect.new(4, 420, 327, 50))
      b.font.name = Font.default_name
      b.font.size = 16
      b.font.bold = false
      b.font.italic = false
      b.font.outline = false
      b.font.shadow = false
      b.font.color = Color.new(170, 170, 170)
      b.draw_text(330, 434, 300, 22, PortVersion.text, 2)
      @port_version_bitmap = b
      @back_bitmap = b
    end

    alias port_version_dispose dispose
    def dispose
      port_version_dispose
      @port_version_bitmap.dispose if @port_version_bitmap && !@port_version_bitmap.disposed?
    end
  end
end
