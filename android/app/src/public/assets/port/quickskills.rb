#==============================================================================
# Quick Skills - CoN Android Port (original implementation, GPL-2.0)
#------------------------------------------------------------------------------
# Lets the player cast a skill from the map with a trigger button.
#
#   Skill menu : highlight a skill and press L2 or R2 to assign it to that
#                trigger (press again on the same skill to clear the slot).
#   On the map : L2 / R2 casts the assigned skill, exactly as the skill menu
#                would (usability, cost, effects, common events).
#
# The Android launcher maps L2 / R2 (controller triggers and the on-screen
# L2 / R2 buttons) to the engine's F7 / F8 inputs, which the game never uses.
# Assignments are stored in $game_system, i.e. in the save file.
#==============================================================================
module QuickSkills
  SLOTS = [[:F7, "L2"], [:F8, "R2"]]

  def self.binds
    $game_system.quick_skills
  end

  # The slot whose trigger was just pressed: [input_symbol, label] or nil.
  def self.triggered_slot
    SLOTS.find { |sym, _| Input.trigger?(sym) }
  end

  # [actor, skill] for a slot, or nil if it is empty or no longer valid.
  def self.lookup(sym)
    actor_id, skill_id = binds[sym]
    return nil unless actor_id && skill_id
    actor = $game_actors[actor_id]
    skill = $data_skills[skill_id]
    return nil unless actor && skill
    return nil unless $game_party.members.include?(actor)
    return nil unless actor.skills.include?(skill)
    [actor, skill]
  end

  # Same targeting as the menu, with single-ally skills aimed at the caster.
  def self.targets(user, skill)
    return [] unless skill.for_friend?
    skill.for_all? ? $game_party.members : [user]
  end

  # Returns the message to display.
  def self.cast(sym, label)
    actor, skill = lookup(sym)
    unless actor
      Sound.play_buzzer
      return "#{label}: no skill assigned (Skills menu > #{label})"
    end
    tgts = targets(actor, skill)
    usable = actor.usable?(skill) &&
             (!skill.for_friend? || tgts.any? { |t| t.item_test(actor, skill) })
    unless usable
      Sound.play_buzzer
      return "#{skill.name}: can't be used now"
    end
    Sound.play_use_skill
    actor.use_item(skill)
    tgts.each { |t| skill.repeats.times { t.item_apply(actor, skill) } }
    SceneManager.goto(Scene_Gameover) if $game_party.all_dead?
    "#{skill.name}"
  end
end

class Game_System
  def quick_skills
    @quick_skills ||= {}
  end
end

#------------------------------------------------------------------------------
# Skill menu: assign / clear with L2 / R2
#------------------------------------------------------------------------------
class Scene_Skill
  # Hint shown in the (otherwise empty) help box at the top while the skill
  # type list (Skill / Magic / Memorize Spells) has focus; once a list is
  # opened the box shows skill descriptions again.
  HINT = '\c[16]Press L2 or R2 to bind skills to shoulder buttons'

  alias quick_skills_update update
  def update
    quick_skills_update
    if @command_window && @command_window.active && @help_window
      @help_window.set_text(HINT)
    end
    quick_skills_check_assign if @item_window && @item_window.active
  end

  def quick_skills_check_assign
    sym, label = QuickSkills.triggered_slot
    return unless sym
    skill = @item_window.item
    unless skill.is_a?(RPG::Skill)
      Sound.play_buzzer
      return
    end
    if QuickSkills.binds[sym] == [@actor.id, skill.id]
      QuickSkills.binds.delete(sym)
      text = "#{label}: cleared"
    else
      QuickSkills.binds[sym] = [@actor.id, skill.id]
      text = "#{label}: #{skill.name}"
    end
    Sound.play_ok
    @help_window.set_text(text) if @help_window
  end
end

#------------------------------------------------------------------------------
# Map: cast with L2 / R2, with a short on-screen notice
#------------------------------------------------------------------------------
class Scene_Map
  alias quick_skills_start start
  def start
    quick_skills_start
    @quick_skill_toast = Sprite.new
    @quick_skill_toast.bitmap = Bitmap.new(Graphics.width, 32)
    @quick_skill_toast.z = 500
    @quick_skill_toast.opacity = 0
    @quick_skill_toast_time = 0
  end

  alias quick_skills_terminate terminate
  def terminate
    quick_skills_terminate
    if @quick_skill_toast
      @quick_skill_toast.bitmap.dispose
      @quick_skill_toast.dispose
      @quick_skill_toast = nil
    end
  end

  alias quick_skills_update update
  def update
    quick_skills_update
    return unless @quick_skill_toast && !@quick_skill_toast.disposed?
    quick_skills_update_toast
    return if SceneManager.scene != self
    return if $game_map.interpreter.running? || $game_message.busy?
    sym, label = QuickSkills.triggered_slot
    quick_skills_show(QuickSkills.cast(sym, label)) if sym
  end

  def quick_skills_show(text)
    b = @quick_skill_toast.bitmap
    b.clear
    b.fill_rect(0, 4, b.width, 24, Color.new(0, 0, 0, 160))
    b.draw_text(0, 4, b.width, 24, text, 1)
    @quick_skill_toast.y = 8
    @quick_skill_toast.opacity = 255
    @quick_skill_toast_time = 90
  end

  def quick_skills_update_toast
    return if @quick_skill_toast_time <= 0
    @quick_skill_toast_time -= 1
    @quick_skill_toast.opacity = [@quick_skill_toast_time * 8, 255].min
  end
end
