/*
 * Flyboy Patches
 * https://github.com/flyboy-byte/flyboy-patches
 *
 * Hooks the main screen the way Hushfacebook's SettingsPatch does
 * (https://github.com/SysAdminDoC/Hushfacebook, GPL-3.0, Copyright 2026 Hushfacebook contributors).
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */
package app.morphe.patches.facebook.settings

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patches.facebook.misc.extension.FLYBOY_ENTRY
import app.morphe.patches.facebook.misc.extension.MAIN_TAB_ACTIVITY
import app.morphe.patches.facebook.misc.extension.declaredInHierarchy
import app.morphe.patches.facebook.misc.extension.facebookExtensionPatch
import app.morphe.patches.shared.compat.AppCompatibilities

/**
 * Lets the main screen see the "Marketplace settings" launcher shortcut's request. The extension
 * publishes the shortcut and shows the settings dialog; these two calls only tell it when the main
 * screen is created or gets a new intent. Each goes first in its method and passes only parameter
 * registers, so no scratch register is touched.
 */
internal val flyboySettingsPatch = bytecodePatch {
    dependsOn(facebookExtensionPatch)
    compatibleWith(*AppCompatibilities.facebook())

    execute {
        declaredInHierarchy(MAIN_TAB_ACTIVITY, "onCreate", "Landroid/os/Bundle;").addInstruction(
            0,
            "invoke-static/range { p0 .. p0 }, $FLYBOY_ENTRY->onActivityCreate(Landroid/app/Activity;)V",
        )
        declaredInHierarchy(MAIN_TAB_ACTIVITY, "onNewIntent", "Landroid/content/Intent;").addInstruction(
            0,
            "invoke-static/range { p0 .. p1 }, $FLYBOY_ENTRY->onNewIntent(Landroid/app/Activity;Landroid/content/Intent;)V",
        )
    }
}
