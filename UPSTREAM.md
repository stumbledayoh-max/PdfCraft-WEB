# Upstream provenance

The following open-source projects were researched and used as authorized by
the requester. No Nintendo, Sony, Microsoft, Unity or Google endorsement is
implied.

## QCXR-XR-Wrapper

- Repository: https://github.com/QuestCraftPlusPlus/QCXR-XR-Wrapper
- Inspected commit: `5aeb178085f36e3f4db70a548330d05f34bdf897`
- License: GNU LGPL v3; see `upstream/qcxr/LICENSE`.
- The bundled `app/libs/Pojlib-release.aar` comes from this project's
  `Assets/Plugins/Android/Pojlib-release.aar`.

## pojlib

- Repository: https://github.com/questcraftplusplus/pojlib
- Inspected commit: `55b47b7988eb6be355abfd1cd953acdb0b298339`
- License: GNU LGPL v3; see `upstream/pojlib/LICENSE`.
- The Android/Java source was inspected for the wrapper integration and input
  bridge. The AAR is included as a binary dependency in this build.

## Joy-Con protocol references

- https://github.com/dekuNukem/Nintendo_Switch_Reverse_Engineering
  (Bluetooth HID report layouts, subcommands and IMU sample format)
- https://github.com/JibbSmart/JoyShockLibrary
  (independent implementation reference for report decoding and axis handling)
- https://github.com/wesleyboar/JoyUnlock
  (independent compact `0x3f` left/right button-layout reference; no code copied)

BoardCraft's parser and activities are new code; the projects above are not
redistributed as a complete QCXR application in this repository.
