#==============================================================================
# Quick save - CoN Android Port (original implementation, GPL-2.0)
#------------------------------------------------------------------------------
# Saves to the first save slot ("Memory 1") from the map, the same way the
# Save menu does (same file format and preview picture).
#
# The Android launcher sends F10 for the on-screen SAVE button and for L2 + R2
# held together for a second on a controller. Saving is refused, with a short
# notice, wherever the game's own Save command would not be reachable: while
# an event or message is running, during a transfer, or when the game has
# disabled saving.
#
# Like opening the menu, the map scene is left for a moment so the game can
# put away its on-screen objects (some scripts keep sprites in the map data,
# which cannot be saved); a still picture of the map stays on screen
# meanwhile. The previous Memory 1 file is restored if saving fails.
#==============================================================================
module QuickSave
  KEY = :F10
  SLOT = 0
  NOTICE_FRAMES = 120

  class << self
    attr_accessor :snapshot, :pending_notice
  end

  def self.pressed?
    Input.respond_to?(:triggerex?) && Input.triggerex?(KEY)
  end

  def self.slot_name
    "#{Vocab::File} #{SLOT + 1}"
  end

  def self.save
    file = DataManager.make_filename(SLOT)
    backup = File.exist?(file) ? File.binread(file) : nil
    ok = begin
      if DataManager.respond_to?(:save_game_with_preview)
        DataManager.save_game_with_preview(SLOT)
      else
        DataManager.save_game(SLOT)
      end
    rescue StandardError
      false
    end
    ok = false unless ok && File.exist?(file)
    File.binwrite(file, backup) if !ok && backup
    ok
  end

  # Small fading text box at the top of the screen.
  class Notice
    def initialize
      @sprite = Sprite.new
      @sprite.z = 1000
      @sprite.bitmap = Bitmap.new(Graphics.width, 32)
      @sprite.visible = false
      @frames = 0
    end

    def show(text)
      b = @sprite.bitmap
      b.clear
      b.font.size = 20
      w = [b.text_size(text).width + 32, Graphics.width].min
      x = (Graphics.width - w) / 2
      b.fill_rect(x, 2, w, 28, Color.new(0, 0, 0, 170))
      b.draw_text(x, 2, w, 28, text, 1)
      @sprite.opacity = 255
      @sprite.visible = true
      @frames = NOTICE_FRAMES
    end

    def hide
      @sprite.visible = false
      @frames = 0
    end

    def update
      return unless @frames > 0
      @frames -= 1
      @sprite.opacity = @frames * 255 / 30 if @frames < 30
      @sprite.visible = false if @frames == 0
    end

    def dispose
      @sprite.bitmap.dispose
      @sprite.dispose
    end
  end
end

# Shown for one frame while saving: the still picture of the map.
class Scene_PortQuickSave < Scene_Base
  def start
    super
    @background = Sprite.new
    @background.bitmap = QuickSave.snapshot
    ok = QuickSave.save
    if ok
      Sound.play_save
      QuickSave.pending_notice = "Quick saved to #{QuickSave.slot_name}"
    else
      Sound.play_buzzer
      QuickSave.pending_notice = "Quick save failed"
    end
  end

  def perform_transition
    Graphics.transition(0)
  end

  def update
    super
    return_scene
  end

  def terminate
    super
    @background.dispose
    if QuickSave.snapshot
      QuickSave.snapshot.dispose
      QuickSave.snapshot = nil
    end
  end
end

class Scene_Map
  alias quicksave_start start
  def start
    quicksave_start
    @quicksave_notice = QuickSave::Notice.new
    if QuickSave.pending_notice
      @quicksave_notice.show(QuickSave.pending_notice)
      QuickSave.pending_notice = nil
    end
  end

  alias quicksave_update update
  def update
    quicksave_update
    return unless @quicksave_notice
    @quicksave_notice.update
    quicksave_execute if QuickSave.pressed? && !scene_changing?
  end

  alias quicksave_terminate terminate
  def terminate
    quicksave_terminate
    if @quicksave_notice
      @quicksave_notice.dispose
      @quicksave_notice = nil
    end
  end

  def quicksave_allowed?
    !$game_system.save_disabled &&
      !$game_map.interpreter.running? &&
      !$game_message.busy? &&
      !$game_message.visible &&
      !$game_player.transfer?
  end

  def quicksave_execute
    unless quicksave_allowed?
      Sound.play_buzzer
      @quicksave_notice.show("Can't save here right now")
      return
    end
    @quicksave_notice.hide
    QuickSave.snapshot = Graphics.snap_to_bitmap
    SceneManager.call(Scene_PortQuickSave)
  end
end
