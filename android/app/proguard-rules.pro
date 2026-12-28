# Keep kotlinx-serialization serializable classes (name matching, etc.)
-keepattributes *Annotation*, InnerClasses, Signature, *_:Any?

-keep,includedescriptorclasses class com.example.ideavault.data.$* { *; }