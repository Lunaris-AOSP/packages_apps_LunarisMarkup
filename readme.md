# Lunaris Markup

A screenshot and image editor for Lunaris AOSP. It can crop, rotate, draw with a pen or highlighter, add arrows and shapes, blur or pixelate, add text and erase. It can also copy text out of an image, and blur the phone numbers, card numbers, codes and email addresses in it.

## Build

Put this repository in your source tree (for example, packages/apps/LunarisMarkup), then add the module to your product's package list.

Also, don't forget to remove GMS Markup or add an override to avoid duplication or conflicts:

```make
PRODUCT_PACKAGES += \
    LunarisMarkup
```

## Text recognition

Copying text and automatic blurring run on the device with TensorFlow Lite, using `tensorflowlite_java` and `libtensorflowlite_jni` from the source tree.

The model is not part of the app. The first use offers to download it (3.2 MB) from [depth_models](https://github.com/Lunaris-AOSP/depth_models), at the address in `text_model_base_url`. The files are checked against the sizes and SHA-256 hashes in `TextModels.kt`, so replacing a model means updating those too.

The files are PP-OCRv6 tiny (Apache-2.0) from PaddleOCR, converted to TensorFlow Lite using only operators that TensorFlow Lite 2.9 supports.

## Use it as the screenshot editor

Point SystemUI at Markup with a resource overlay, for example in
`overlay/frameworks/base/packages/SystemUI/res/values/config.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="config_preferredScreenshotEditor" translatable="false">org.lunaris.markup/org.lunaris.markup.MarkupActivity</string>
</resources>
```

Markup also accepts any `android.intent.action.EDIT` intent for a `content://` image, so other apps can open it as an editor too.

Saving an edit opened from the screenshot preview replaces the original screenshot. Images opened from other apps are kept, and the edit is saved as a separate `_edited` copy.
