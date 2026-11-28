#==============================================================================
# Cradle of Nightmare - Android port compatibility layer (postload)
#------------------------------------------------------------------------------
# Runs AFTER the game's scripts are defined, right before rgss_main.
# Part of the unofficial Android launcher; contains no game code.
#==============================================================================

# Language picker: always start the game's real first scene (English build).
if SceneManager.respond_to?(:lang_select_first_scene_class)
  class << SceneManager
    def first_scene_class
      lang_select_first_scene_class
    end
  end
end

# Fullscreen++ (Win32 window management): restore the engine's own methods.
# Its F5/F6 window toggles make no sense on a phone screen.
class << Graphics
  alias_method :update, :zeus_fullscreen_update if method_defined?(:zeus_fullscreen_update)
  alias_method :resize_screen, :zeus_fullscreen_resize_screen if method_defined?(:zeus_fullscreen_resize_screen)
end
