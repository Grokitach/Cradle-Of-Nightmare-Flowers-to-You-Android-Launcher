#==============================================================================
# Map edges - CoN Android Port (original implementation, GPL-2.0)
#------------------------------------------------------------------------------
# The game runs at 667x487, but the camera stops at whole tiles
# (667 / 32 = 20 columns, 487 / 32 = 15 rows). At the right and bottom edges
# of a map, and on maps smaller than the screen, the last pixels of the
# screen lie outside the map. The VX Ace tilemap repeats the map there, so a
# strip of tiles from the other side of the map showed up (also with other
# RGSS players such as JoiPlay).
#
# On maps that do not loop, that area is now covered in black. The cover sits
# just above the map layer and below pictures, the light layer and windows.
#==============================================================================
class Spriteset_Map
  alias port_edge_create_viewports create_viewports
  def create_viewports
    port_edge_create_viewports
    @port_edge_viewport = Viewport.new
    @port_edge_viewport.z = 1
    @port_edge_bitmap = Bitmap.new(Graphics.width, Graphics.height)
    @port_edge_bitmap.fill_rect(@port_edge_bitmap.rect, Color.new(0, 0, 0))
    # left, right, top, bottom
    @port_edge_sprites = Array.new(4) do
      s = Sprite.new(@port_edge_viewport)
      s.bitmap = @port_edge_bitmap
      s.visible = false
      s
    end
  end

  alias port_edge_dispose_viewports dispose_viewports
  def dispose_viewports
    if @port_edge_sprites
      @port_edge_sprites.each { |s| s.dispose unless s.disposed? }
      @port_edge_bitmap.dispose unless @port_edge_bitmap.disposed?
      @port_edge_viewport.dispose unless @port_edge_viewport.disposed?
      @port_edge_sprites = nil
    end
    port_edge_dispose_viewports
  end

  alias port_edge_update update
  def update
    port_edge_update
    port_update_edges if @port_edge_sprites
  end

  def port_update_edges
    gw = Graphics.width
    gh = Graphics.height
    l, r, t, b = @port_edge_sprites
    # Screen position of the map's top-left corner (as the tilemap places it).
    mx = -(($game_map.display_x * 32).to_i) - @viewport1.ox
    my = -(($game_map.display_y * 32).to_i) - @viewport1.oy
    mw = $game_map.width * 32
    mh = $game_map.height * 32
    if $game_map.loop_horizontal?
      port_edge_set(l, 0, 0, 0, 0)
      port_edge_set(r, 0, 0, 0, 0)
    else
      port_edge_set(l, 0, 0, mx, gh)
      port_edge_set(r, mx + mw, 0, gw - (mx + mw), gh)
    end
    if $game_map.loop_vertical?
      port_edge_set(t, 0, 0, 0, 0)
      port_edge_set(b, 0, 0, 0, 0)
    else
      port_edge_set(t, 0, 0, gw, my)
      port_edge_set(b, 0, my + mh, gw, gh - (my + mh))
    end
  end

  def port_edge_set(s, x, y, w, h)
    if w <= 0 || h <= 0
      s.visible = false
      return
    end
    s.x = x
    s.y = y
    s.src_rect.set(0, 0, w, h)
    s.visible = true
  end
end
