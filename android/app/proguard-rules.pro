# The app has no reflection, no JNI and no serialization, so R8 needs no help.
# Drawables are referenced by generated R constants rather than by name lookup,
# which is why resource shrinking is safe here.
