#==============================================================================
# Atmosphere mods - CoN Android Port (original implementation, GPL-2.0)
#------------------------------------------------------------------------------
# Two optional settings from the Android side menu. The launcher writes them
# to ../atmosphere.txt ("dark=N" and "fog=N", N = 0 to 3) and the game
# picks them up within half a second, no restart needed. Both are off (0) by
# default, which leaves the game exactly as it was.
#
# Darkness: on maps where the game darkens the screen around the character's
# lantern (script 226, 【KH】灯光), the dark layer is made much stronger and
# the lantern brighter, so only the area around the character and other
# light sources stays visible. Maps without a lantern are not changed.
#
# Fog: the fog layers of the game (script 343, 【TA】地图雾气) are drawn more
# opaque. Maps and battles without fog are not changed.
#==============================================================================
module Atmosphere
  FILE = "../atmosphere.txt"
  # Minimum opacity of the dark layer, per level.
  DARK_OPACITY = [0, 110, 150, 190]
  # Lantern drawn this much stronger, so the lit area stays as bright.
  LANTERN_BOOST = [1.0, 1.25, 1.45, 1.6]
  # How far the layer's colour goes towards plain darkness, per level.
  DARK_NEUTRAL = [0.0, 0.3, 0.45, 0.6]
  # Fog opacity multiplier, per level.
  FOG_SCALE = [1.0, 1.5, 2.0, 3.2]

  @dark = 0
  @fog = 0
  @mtime = nil
  @tick = 0

  class << self
    attr_reader :dark, :fog
    # The dark layer is currently strengthened (kept here, not in the game's
    # objects, so that nothing of it ends up in save files).
    attr_accessor :active
  end

  def self.poll(force = false)
    @tick += 1
    return unless force || @tick % 30 == 0
    mtime = File.mtime(FILE) rescue nil
    return if !force && mtime == @mtime
    @mtime = mtime
    text = (File.read(FILE) rescue "")
    @dark = level(text[/dark=(\d+)/, 1])
    @fog = level(text[/fog=(\d+)/, 1])
  end

  def self.level(s)
    v = s.to_i
    v.between?(0, 3) ? v : 0
  end

  # Opacity for the dark layer when the game asks for +base+.
  def self.dark_opacity(base, lantern_visible)
    return base if @dark == 0 || !lantern_visible || base <= 0
    [base, DARK_OPACITY[@dark]].max
  end

  # The dark layer is subtracted from the screen, so a colour like
  # (130, 130, 0) only tints it; pull it towards white (= towards black on
  # screen) and keep some of the game's tint.
  def self.dark_color(c)
    k = DARK_NEUTRAL[@dark]
    Color.new(c.red + (255 - c.red) * k, c.green + (255 - c.green) * k,
              c.blue + (255 - c.blue) * k)
  end

  def self.lantern_opacity(o)
    return o unless @active
    [(o * LANTERN_BOOST[@dark]).round, 255].min
  end

  def self.fog_opacity(o)
    return o if @fog == 0
    [(o * FOG_SCALE[@fog]).round, 255].min
  end
end

Atmosphere.poll(true)

class Scene_Base
  alias atmosphere_update update
  def update
    Atmosphere.poll
    atmosphere_update
  end
end

if defined?(Light_Core) && Spriteset_Map.method_defined?(:update_lights)
  class Light_DSource
    alias atmosphere_opacity opacity
    def opacity
      Atmosphere.lantern_opacity(atmosphere_opacity)
    end
  end

  class Light_Surface
    alias atmosphere_color color
    def color
      c = atmosphere_color
      Atmosphere.active ? Atmosphere.dark_color(c) : c
    end
  end

  class Spriteset_Map
    alias atmosphere_update_lights update_lights
    def update_lights
      surface = $game_map.light_surface
      effect = $game_map.effect_surface
      if surface && !surface.disposed?
        # The game sets the layer's opacity only when it changes it; set it
        # every frame so that the setting can be turned off again.
        base = effect.alpha
        surface.opacity = Atmosphere.dark_opacity(base, $game_map.lantern.visible)
        Atmosphere.active = surface.opacity != base
      end
      atmosphere_update_lights
    end
  end
end

if defined?(PlaneFog)
  class PlaneFog
    alias atmosphere_max_opacity max_opacity
    def max_opacity
      Atmosphere.fog_opacity(atmosphere_max_opacity)
    end
  end
end
