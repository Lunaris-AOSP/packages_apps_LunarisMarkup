# Lunaris Markup

A screenshot and image editor for Lunaris AOSP. It can crop, rotate, draw with a pen or highlighter, blur or pixelate, add text and erase.

## Build

Put this repository in your source tree (for example, packages/apps/LunarisMarkup), then add the module to your product's package list.

Also, don't forget to remove GMS Markup or add an override to avoid duplication or conflicts:

```make
PRODUCT_PACKAGES += \
    LunarisMarkup
```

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
