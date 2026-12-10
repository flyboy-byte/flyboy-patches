/*
 * Copyright 2026 Hushfacebook contributors
 * https://github.com/SysAdminDoc/Hushfacebook
 *
 * Modified for Flyboy Patches, 2026: only holdsString, from the original's feed/Recommendations.kt,
 * which pulls in the feed story model.
 */
package app.morphe.patches.facebook.feed

import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.StringReference

/** Whether [method] loads exactly [string]. */
internal fun holdsString(method: Method, string: String): Boolean =
    method.implementation?.instructions?.any {
        ((it as? ReferenceInstruction)?.reference as? StringReference)?.string == string
    } == true
