#==============================================================================
# Map performance fixes - CoN Android Port (original implementation, GPL-2.0)
#------------------------------------------------------------------------------
# Removes per-frame work that never changes what is on screen. Measured on
# the overworld with ~100 events; this matters most on slower phone GPUs.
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
