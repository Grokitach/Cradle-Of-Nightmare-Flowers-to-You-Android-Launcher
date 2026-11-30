#==============================================================================
# Performance fixes - CoN Android Port (original implementation, GPL-2.0)
#------------------------------------------------------------------------------
# Removes per-frame work that never changes what is on screen. Measured on
# the overworld with ~100 events and in battle; this matters most on slower
# phones.
#
# 1. Variable HUD (script "特殊道具数量", Euphoria Variable HUD): the game
#    clears and redraws its full-screen window every frame, even while it is
#    hidden. It is now redrawn only when it is shown or one of its two
#    values changes.
# 2. Lighting (script "【KH】灯光"): the lantern light was copied into a new
#    bitmap every frame although that copy is only needed when wall shadows
#    are cut into it; lights entirely off screen were never skipped (the
#    off-screen test used "and" instead of "or"); and the light layer was
#    redrawn even while fully transparent.
# 3. Battle gauges (script "【VM】平滑值槽"): after every hit each HP/MP/TP
#    gauge is redrawn on every frame for about a second while it slides, and
#    each redraw cut the slanted ends pixel by pixel (~70 set_pixel calls).
#    The same pixels are now drawn one row at a time, and frames where
#    nothing visible changed are skipped.
# 4. Battle log: every new line redrew all lines, one draw call per
#    character. Lines already on screen are now kept, and runs of plain
#    characters are drawn with one call.
# 5. Battle status window: the game often refreshes it several times in the
#    same frame; repeats within a frame are now drawn once, before the frame
#    is shown.
# 6. Save / load screen (script "【水镜】截图存档"): each slot's preview picture
#    was rebuilt with ~36,000 set_pixel calls whenever it was first shown
#    (seconds on a phone). It is now written as a small BMP file and loaded
#    in one call; the picture is identical.
# 7. Battle target window (heal / item on an ally): its gauges kept the
#    values from the last time it was open and slid from there on every
#    opening. They now start at the current values.
#==============================================================================

if defined?(Window_Variable)
  class Window_Variable
    alias perf_refresh_and_draw refresh_and_draw
    def refresh_and_draw
      key = [$game_variables[23], $game_variables[293]]
      return if !visible || key == @perf_key
      @perf_key = key
      perf_refresh_and_draw
    end
  end

  class Scene_Map
    # The game sets visibility before calling refresh_and_draw each frame;
    # forget the cached values while hidden so it redraws when shown again.
    alias perf_varhud_update update
    def update
      perf_varhud_update
      if @hud && !@hud.disposed? && !@hud.visible
        @hud.instance_variable_set(:@perf_key, nil)
      end
    end
  end
end

if defined?(Light_Core) && Spriteset_Map.method_defined?(:update_lights)
  class Light_DSource
    # The cached bitmap for the current direction (no copy).
    def perf_graphic
      @bitmap[@char.direction]
    end
  end

  class Game_Event
    # Same as the original, but lights fully off screen are skipped
    # (the original test could never be true).
    def draw_light
      sx = @light.sx
      sy = @light.sy
      w = @light.w
      h = @light.h
      return if sx > 667 || sy > 487 || sx + w < 0 || sy + h < 0
      $game_map.light_surface.bitmap.blt(sx, sy, @light.bitmap, Rect.new(0, 0, w, h), @light.opacity)
    end
  end

  class Spriteset_Map
    def update_lights
      surface = $game_map.light_surface
      return if surface.nil? || surface.disposed?
      # Fully transparent layer: nothing to draw (redrawn as soon as it fades in).
      return if surface.opacity == 0
      bmp = surface.bitmap
      bmp.clear
      bmp.fill_rect(0, 0, 667, 487, $game_map.effect_surface.color)
      $game_map.light_sources.each { |source| source.draw_light }
      lantern = $game_map.lantern
      return unless lantern.visible
      x = lantern.x
      y = lantern.y
      r = lantern.range
      sx = x + r
      sy = y + r
      dr = r * 2
      shadows = $game_map.surfaces.select { |s| s.visible?(sx, sy) && s.within?(x, x + dr, y, y + dr) }
      if shadows.empty?
        bmp.blt(lantern.sx, lantern.sy, lantern.perf_graphic, Rect.new(0, 0, dr, dr), lantern.opacity)
      else
        btr = lantern.get_graphic
        shadows.each { |s| s.render_shadow(x, y, sx, sy, r, btr) }
        bmp.blt(lantern.sx, lantern.sy, btr, Rect.new(0, 0, dr, dr), lantern.opacity)
        btr.dispose
      end
    end
  end
end

if defined?(Special_Gauge) && defined?(SPECIAL_GAUGES)
  class Special_Gauge
    # What the gauge currently shows; a redraw is skipped while it is unchanged.
    def perf_key
      [(@width * @cur_rate).to_i, (@width * @max_rate).to_i, @cur_rate > @max_rate,
       @cur_val.to_i, @max_val && @cur_val && @cur_val < @max_val / 4, @vocab, @max_val]
    end

    alias perf_refresh refresh
    def refresh
      perf_refresh
      @perf_key = perf_key
    end

    def update
      update_fall_sprites
      return if @cur_rate == @max_rate && @cur_val == @set_val
      @cur_rate -= @speed_rate if @cur_rate > @max_rate
      @cur_rate += @speed_rate if @cur_rate < @max_rate
      @cur_rate = @max_rate if (@cur_rate - @max_rate).abs < @speed_rate
      @cur_rate = @max_rate if SPECIAL_GAUGES::STATIC_GAUGE
      return unless @vocab
      @cur_val -= @speed if @cur_val > @set_val
      @cur_val += @speed if @cur_val < @set_val
      @cur_val = @set_val if (@cur_val - @set_val).abs < @speed
      @cur_val = @set_val if SPECIAL_GAUGES::STATIC_NUMBERS
      refresh unless perf_key == @perf_key
    end

    alias perf_draw_gauge draw_gauge
    def draw_gauge(x, y, width, rate, color1, color2)
      return perf_draw_gauge(x, y, width, rate, color1, color2) unless SPECIAL_GAUGES::GAUGE_STYLE == :slant
      # Same as the original with GAUGE_STYLE :slant, drawing whole rows
      # instead of single pixels (identical result).
      c = @window.contents
      fill_w = (width * rate).to_i
      fill_ww = (width * @max_rate).to_i
      gauge_y = y + @window.line_height - @height - 1
      c.fill_rect(x, gauge_y, width, @height, @window.gauge_back_color)
      if SPECIAL_GAUGES::GAUGE_SLIDE_STYLE == :fancy
        color1.alpha -= 150; color2.alpha -= 150
        if rate > @max_rate
          c.gradient_fill_rect(x, gauge_y + 1, fill_w, @height - 2, color1, color2)
          color1.alpha += 150; color2.alpha += 150
          c.gradient_fill_rect(x, gauge_y + 1, fill_ww, @height - 2, color1, color2)
        else
          c.gradient_fill_rect(x, gauge_y + 1, fill_ww, @height - 2, color1, color2)
          color1.alpha += 150; color2.alpha += 150
          c.gradient_fill_rect(x, gauge_y + 1, fill_w, @height - 2, color1, color2)
        end
      elsif SPECIAL_GAUGES::GAUGE_SLIDE_STYLE == :normal
        c.gradient_fill_rect(x, gauge_y + 1, fill_w, @height - 2, color1, color2)
      elsif SPECIAL_GAUGES::GAUGE_SLIDE_STYLE == :fall
        c.gradient_fill_rect(x, gauge_y + 1, rate > @max_rate ? fill_ww : fill_w, @height - 2, color1, color2)
      end
      edge = @window.gauge_back_color
      @height.times do |r|
        yy = gauge_y + r
        # Left end: clear (height-1-r) pixels, then one edge pixel.
        n = @height - 1 - r
        c.clear_rect(x, yy, n, 1) if n > 0
        c.fill_rect(x + n, yy, 1, 1, edge)
        # Right end: clear r pixels ending at x + width, then one edge pixel.
        c.clear_rect(x + width - r + 1, yy, r, 1) if r > 0
        c.fill_rect(x + width - r, yy, 1, 1, edge)
      end
    end
  end
end

if defined?(Window_BattleLog)
  class Window_BattleLog
    def refresh
      draw_background
      old = @perf_lines
      if old && @perf_contents.equal?(contents) && !contents.disposed?
        # Keep the leading lines that are already drawn.
        same = 0
        same += 1 while same < old.size && same < @lines.size && old[same] == @lines[same]
        # Rows of lines that were removed.
        (@lines.size...old.size).each { |i| contents.clear_rect(0, i * line_height, contents.width, line_height) }
        (same...@lines.size).each { |i| draw_line(i) }
      else
        contents.clear
        @lines.size.times { |i| draw_line(i) }
      end
      @perf_lines = @lines.map { |l| l.dup }
      @perf_contents = contents
    end
  end
end

if defined?(Window_BattleLog)
  class Window_BattleLog
    PERF_PLAIN = /\A[^\r\n\f\e]+/
    def process_character(c, text, pos)
      return super unless c.size == 1 && c !~ /[\r\n\f\e]/
      run = c
      if (more = text[PERF_PLAIN])
        run = c + more
        text.slice!(0, more.size)
      end
      w = text_size(run).width
      draw_text(pos[:x], pos[:y], w * 2, pos[:height], run)
      pos[:x] += w
    end
  end
end

if defined?(Window_BattleStatus)
  module PerfDeferredRefresh
    @pending = []
    def self.add(w); @pending << w; end
    def self.flush
      return if @pending.empty?
      list = @pending
      @pending = []
      list.each { |w| w.perf_flush_refresh }
    end
  end

  class << Graphics
    [:update, :wait, :transition, :freeze, :snap_to_bitmap, :fadeout, :fadein].each do |m|
      next unless method_defined?(m)
      alias_method "perf_deferred_#{m}", m
      define_method(m) do |*a, &b|
        PerfDeferredRefresh.flush
        send("perf_deferred_#{m}", *a, &b)
      end
    end
  end

  class Window_BattleStatus
    alias perf_status_refresh refresh
    def refresh
      if @perf_refresh_frame == Graphics.frame_count
        # Already drawn this frame: draw once more just before it is shown.
        unless @perf_refresh_pending
          @perf_refresh_pending = true
          PerfDeferredRefresh.add(self)
        end
      else
        @perf_refresh_frame = Graphics.frame_count
        @perf_refresh_pending = false
        perf_status_refresh
      end
    end

    def perf_flush_refresh
      return unless @perf_refresh_pending
      @perf_refresh_pending = false
      perf_status_refresh unless disposed?
    end
  end
end

if defined?(DataManager) && DataManager.respond_to?(:array_to_bitmap)
  module PerfPreview
    DIR = "../port_cache"          # next to the game folder, not inside it
    MOUNT = "port_cache"
    FILE = "preview.bmp"

    # The engine only finds files that existed when its path list was built,
    # so the folder is mounted (and listed) once, with the file already in it.
    def self.ready?
      return @ready unless @ready.nil?
      @ready = begin
        unless File.directory?(DIR)
          Dir.respond_to?(:lynn_mkdir) ? Dir.lynn_mkdir(DIR) : Dir.mkdir(DIR)
        end
        path = "#{DIR}/#{FILE}"
        File.binwrite(path, bmp([[0]])) unless File.exist?(path)
        System.mount(File.expand_path(DIR), MOUNT, true)
        true
      rescue StandardError
        false
      end
    end

    # 24-bit BMP from the save format: data[x][y] = 0xRRGGBB.
    def self.bmp(data)
      w = data.size
      h = data[0].size
      pad = "\0" * ((4 - (w * 3) % 4) % 4)
      rows = []
      (h - 1).downto(0) do |y|
        row = []
        data.each { |col| v = col[y]; row << (v & 255) << ((v >> 8) & 255) << ((v >> 16) & 255) }
        rows << row.pack("C*") << pad
      end
      body = rows.join
      ["BM", 54 + body.bytesize, 0, 0, 54, 40, w, h, 1, 24, 0, body.bytesize,
       2835, 2835, 0, 0].pack("a2Vv2V V l<2 v2 V6") + body
    end

    def self.to_bitmap(data)
      return nil unless ready?
      File.binwrite("#{DIR}/#{FILE}", bmp(data))
      b = Bitmap.new("#{MOUNT}/#{FILE}")
      return b if b.width == data.size && b.height == data[0].size
      b.dispose
      nil
    rescue StandardError
      nil
    end
  end

  class << DataManager
    alias perf_array_to_bitmap array_to_bitmap
    def array_to_bitmap(data)
      return unless data
      PerfPreview.to_bitmap(data) || perf_array_to_bitmap(data)
    end
  end
end

if defined?(Window_BattleActor) && defined?(Special_Gauge)
  class Window_BattleActor
    def refresh
      @gauges = nil   # new gauges start at the current values (no slide)
      super
    end
  end
end
