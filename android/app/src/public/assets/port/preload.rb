#==============================================================================
# Cradle of Nightmare - Android port compatibility layer (preload)
#------------------------------------------------------------------------------
# Runs BEFORE the game's own (unmodified) Data/Scripts.rvdata2.
# Part of the unofficial Android launcher; contains no game code.
#==============================================================================

#------------------------------------------------------------------------------
# Win32API: the PC release calls Windows DLLs (user32, kernel32, steam_api,
# System/F1AltEnterF12.dll). None exist on Android, so every call becomes a
# harmless stub returning 0 ("not available"), which the game already handles.
#------------------------------------------------------------------------------
Object.send(:remove_const, :Win32API) if Object.const_defined?(:Win32API)

class Win32API
  LANG_FLAG = "CRADLE_LANG_PICKED"

  def initialize(dll, func, *args)
    @dll  = dll.to_s.downcase
    @func = func.to_s
  end

  def call(*args)
    case @func
    when /\AGetPrivateProfileString/
      # (section, key, default, buffer, size, file) -> copy default into buffer
      default = args[2].to_s
      buf = args[3]
      if buf.is_a?(String) && !buf.frozen?
        n = [default.bytesize, buf.bytesize - 1].min
        buf[0, n] = default.byteslice(0, n) if n > 0
        return n
      end
      0
    when /\AGetEnvironmentVariable/
      # The English/Chinese picker is skipped when this flag is "set".
      if args[0].to_s == LANG_FLAG
        buf = args[1]
        buf[0, 1] = "1" if buf.is_a?(String) && !buf.frozen? && buf.bytesize > 0
        return 1
      end
      0
    else
      0
    end
  end
  alias Call call
end

#------------------------------------------------------------------------------
# RGSS3 on Windows silently accepts Bitmap.new(w, h) with h <= 0 (the title
# marquee window is 1px tall, so its contents are 69 x -23). mkxp-z raises
# "failed to create bitmap" instead, so clamp sizes to at least 1.
#------------------------------------------------------------------------------
class Bitmap
  alias android_compat_initialize initialize
  def initialize(*args)
    if args.size == 2 && args.all? { |a| a.is_a?(Numeric) }
      args = args.map { |a| v = a.to_i; v < 1 ? 1 : v }
    end
    android_compat_initialize(*args)
  end
end

#------------------------------------------------------------------------------
# The PC release ships its save folder ("../Save"). A later game script
# replaces Dir.mkdir with a version that cannot create it, so create it here.
#------------------------------------------------------------------------------
["../Save", "Save"].each do |dir|
  begin
    Dir.mkdir(dir) unless File.directory?(dir)
  rescue StandardError
  end
end
