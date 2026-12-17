package io.github.huutien113.patches.zalo.ui

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.classDefByOrNull
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.smali.toInstructions
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference
import io.github.huutien113.patches.zalo.bypass.bypassSignaturePatch
import io.github.huutien113.patches.zalo.settings.settingsPatch
import io.github.huutien113.patches.zalo.shared.Constants.COMPATIBILITY_ZALO
import io.github.huutien113.patches.zalo.shared.addEntryWithContinueLabel
import io.github.huutien113.patches.zalo.shared.methodHasAllStrings
import io.github.huutien113.patches.zalo.shared.methodLocalCount
import io.github.huutien113.patches.zalo.shared.registerDynamicSettingPatch

private const val THEME_COLOR_HELPER = "Lio/github/huutien113/extension/zalo/ui/ThemeColorHelper;"

private val CONTEXT_BASE_TYPES = setOf(
    "Landroid/content/Context;",
    "Landroid/content/ContextWrapper;",
    "Landroid/app/ContextImpl;",
    "Landroid/app/Application;",
    "Landroid/app/Activity;",
    "Landroid/app/Service;",
    "Landroid/view/ContextThemeWrapper;",
    "Landroidx/appcompat/app/AppCompatActivity;",
    "Landroidx/fragment/app/FragmentActivity;",
    "Landroidx/activity/ComponentActivity;",
)

private val VIEW_BASE_TYPES = setOf(
    "Landroid/view/View;",
    "Landroid/view/ViewGroup;",
    "Landroid/widget/FrameLayout;",
    "Landroid/widget/LinearLayout;",
    "Landroid/widget/RelativeLayout;",
    "Landroid/widget/TextView;",
    "Landroid/widget/ImageView;",
    "Landroid/widget/Button;",
    "Landroid/widget/EditText;",
    "Landroidx/appcompat/widget/AppCompatTextView;",
    "Landroidx/appcompat/widget/AppCompatImageView;",
    "Landroidx/appcompat/widget/AppCompatButton;",
    "Landroidx/appcompat/widget/AppCompatEditText;",
    "Landroid/widget/ListView;",
    "Landroid/widget/AbsListView;",
    "Landroid/widget/ScrollView;",
    "Landroid/widget/HorizontalScrollView;",
    "Landroid/widget/GridView;",
    "Landroid/widget/TableLayout;",
    "Landroid/widget/TableRow;",
    "Landroid/widget/CompoundButton;",
    "Landroid/widget/Toolbar;",
)

private data class ThemeCallSite(
    val methodName: String,
    val returnType: String,
    val paramTypes: List<String>,
    val instructionIndex: Int,
    val helperMethodName: String,
    val helperParamTypes: List<String>,
    val helperReturnType: String,
)

private data class ThemeClassBatch(
    val classDef: ClassDef,
    val items: List<ThemeCallSite>,
)

private fun isSubclassOf(
    classType: String,
    baseTypes: Set<String>,
    cache: HashMap<String, Boolean>,
): Boolean {
    val cached = cache[classType]
    if (cached != null) {
        return cached
    }
    val visited = ArrayList<String>()
    var current: String? = classType
    var result = false
    for (hop in 0 until 24) {
        if (current == null || current == "Ljava/lang/Object;") {
            break
        }
        val known = cache[current]
        if (known != null) {
            result = known
            break
        }
        if (baseTypes.contains(current) == true) {
            result = true
            break
        }
        visited.add(current)
        val def = classDefByOrNull(current) ?: break
        current = def.superclass
    }
    for (i in 0 until visited.size) {
        cache[visited[i]] = result
    }
    return result
}

private fun isThemeControllerClass(classDef: ClassDef): Boolean {
    if (AccessFlags.PUBLIC.isSet(classDef.accessFlags) == false ||
        AccessFlags.ABSTRACT.isSet(classDef.accessFlags) == false
    ) {
        return false
    }
    var hasThemeString = false
    var hasFourArgMethod = false
    for (m in classDef.methods) {
        if (hasThemeString == false &&
            methodHasAllStrings(m, listOf("SAVE_SETTING_THEME_SELECTED_POSITION")) == true
        ) {
            hasThemeString = true
        }
        if (hasFourArgMethod == false &&
            AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
            AccessFlags.STATIC.isSet(m.accessFlags) == true &&
            AccessFlags.FINAL.isSet(m.accessFlags) == true &&
            m.returnType == "V" &&
            m.parameterTypes.size == 4 &&
            m.parameterTypes[0].toString() == "I" &&
            m.parameterTypes[1].toString() == "I" &&
            m.parameterTypes[2].toString() == "Ljava/util/ArrayList;" &&
            m.parameterTypes[3].toString() == "Z"
        ) {
            hasFourArgMethod = true
        }
    }
    if (hasThemeString == true && hasFourArgMethod == true) {
        return true
    }
    return false
}

private fun methodMatchesSig(m: Method, name: String, returnType: String, paramTypes: List<String>): Boolean {
    if (m.name != name || m.returnType != returnType) {
        return false
    }
    val params = m.parameterTypes
    if (params.size != paramTypes.size) {
        return false
    }
    for (i in 0 until params.size) {
        if (params[i].toString() != paramTypes[i]) {
            return false
        }
    }
    return true
}

private fun addBeforeAllPrimitiveIntReturns(method: MutableMethod) {
    val impl = method.implementation
        ?: error("Method ${method.definingClass}->${method.name} has no implementation")
    val indices = ArrayList<Int>()
    val regs = ArrayList<Int>()
    val list = impl.instructions
    for (i in 0 until list.size) {
        val insn = list[i]
        if (insn.opcode == Opcode.RETURN && (insn is OneRegisterInstruction) == true) {
            indices.add(i)
            regs.add(insn.registerA)
        }
    }
    if (indices.isEmpty() == true) {
        error("No return in ${method.definingClass}->${method.name}")
    }
    val listSize = list.size
    for (i in indices.size - 1 downTo 0) {
        val idx = indices[i]
        val reg = regs[i]
        val wasLast = idx == listSize - 1
        val smali = if (reg <= 15) {
            """
            invoke-static {v$reg}, $THEME_COLOR_HELPER->onThemedColorExit(I)I
            move-result v$reg
            """.trimIndent()
        } else {
            """
            invoke-static/range {v$reg .. v$reg}, $THEME_COLOR_HELPER->onThemedColorExit(I)I
            move-result v$reg
            """.trimIndent()
        }
        val compiled = smali.toInstructions(method)
        method.replaceInstruction(idx, compiled[0])
        for (j in 1 until compiled.size) {
            if (wasLast == true) {
                method.addInstruction(compiled[j])
            } else {
                method.addInstruction(idx + j, compiled[j])
            }
        }
        val retInsn = BuilderInstruction11x(Opcode.RETURN, reg)
        if (wasLast == true) {
            method.addInstruction(retInsn)
        } else {
            method.addInstruction(idx + compiled.size, retInsn)
        }
    }
}

private fun addBeforeAllVoidReturns(method: MutableMethod, smaliCall: String) {
    val impl = method.implementation
        ?: error("Method ${method.definingClass}->${method.name} has no implementation")
    val list = impl.instructions
    val indices = ArrayList<Int>()
    for (i in 0 until list.size) {
        if (list[i].opcode == Opcode.RETURN_VOID) {
            indices.add(i)
        }
    }
    if (indices.isEmpty() == true) {
        error("No return-void in ${method.definingClass}->${method.name}")
    }
    val listSize = list.size
    for (i in indices.size - 1 downTo 0) {
        val idx = indices[i]
        val wasLast = idx == listSize - 1
        val compiled = smaliCall.toInstructions(method)
        method.replaceInstruction(idx, compiled[0])
        for (j in 1 until compiled.size) {
            if (wasLast == true) {
                method.addInstruction(compiled[j])
            } else {
                method.addInstruction(idx + j, compiled[j])
            }
        }
        val retInsn = BuilderInstruction10x(Opcode.RETURN_VOID)
        if (wasLast == true) {
            method.addInstruction(retInsn)
        } else {
            method.addInstruction(idx + compiled.size, retInsn)
        }
    }
}

private fun resolveHelperTarget(
    ref: MethodReference,
    contextCache: HashMap<String, Boolean>,
    viewCache: HashMap<String, Boolean>,
): Triple<String, List<String>, String>? {
    val dc = ref.definingClass
    val name = ref.name
    val ret = ref.returnType
    val params = ref.parameterTypes
    val count = params.size

    if (dc == "Landroid/content/res/Resources;" && name == "getColor" && ret == "I") {
        if (count == 1 && params[0].toString() == "I") {
            return Triple(
                "getColor",
                listOf("Landroid/content/res/Resources;", "I"),
                "I",
            )
        }
        if (count == 2 && params[0].toString() == "I" && params[1].toString() == "Landroid/content/res/Resources\$Theme;") {
            return Triple(
                "getColor",
                listOf("Landroid/content/res/Resources;", "I", "Landroid/content/res/Resources\$Theme;"),
                "I",
            )
        }
        return null
    }

    if (dc == "Landroid/content/res/Resources;" &&
        name == "getDrawable" &&
        ret == "Landroid/graphics/drawable/Drawable;"
    ) {
        if (count == 1 && params[0].toString() == "I") {
            return Triple(
                "getDrawable",
                listOf("Landroid/content/res/Resources;", "I"),
                "Landroid/graphics/drawable/Drawable;",
            )
        }
        if (count == 2 && params[0].toString() == "I" && params[1].toString() == "Landroid/content/res/Resources\$Theme;") {
            return Triple(
                "getDrawable",
                listOf("Landroid/content/res/Resources;", "I", "Landroid/content/res/Resources\$Theme;"),
                "Landroid/graphics/drawable/Drawable;",
            )
        }
        return null
    }

    if (name == "getColor" && ret == "I" && count == 1 && params[0].toString() == "I") {
        if (isSubclassOf(dc, CONTEXT_BASE_TYPES, contextCache) == true) {
            return Triple(
                "getColor",
                listOf("Landroid/content/Context;", "I"),
                "I",
            )
        }
        return null
    }

    if (name == "getDrawable" &&
        ret == "Landroid/graphics/drawable/Drawable;" &&
        count == 1 &&
        params[0].toString() == "I"
    ) {
        if (isSubclassOf(dc, CONTEXT_BASE_TYPES, contextCache) == true) {
            return Triple(
                "getDrawable",
                listOf("Landroid/content/Context;", "I"),
                "Landroid/graphics/drawable/Drawable;",
            )
        }
        return null
    }

    if (dc == "Landroid/content/res/TypedArray;") {
        if (name == "recycle" && ret == "V" && count == 0) {
            return Triple(
                "typedArrayRecycle",
                listOf("Landroid/content/res/TypedArray;"),
                "V",
            )
        }
        if (name == "getColor" && ret == "I" && count == 2 &&
            params[0].toString() == "I" && params[1].toString() == "I"
        ) {
            return Triple(
                "typedArrayGetColor",
                listOf("Landroid/content/res/TypedArray;", "I", "I"),
                "I",
            )
        }
        if (name == "getColorStateList" && ret == "Landroid/content/res/ColorStateList;" &&
            count == 1 && params[0].toString() == "I"
        ) {
            return Triple(
                "typedArrayGetColorStateList",
                listOf("Landroid/content/res/TypedArray;", "I"),
                "Landroid/content/res/ColorStateList;",
            )
        }
        return null
    }

    if (dc == "Landroid/content/res/Resources\$Theme;") {
        if (name == "resolveAttribute" && ret == "Z" && count == 3 &&
            params[0].toString() == "I" &&
            params[1].toString() == "Landroid/util/TypedValue;" &&
            params[2].toString() == "Z"
        ) {
            return Triple(
                "resolveAttribute",
                listOf("Landroid/content/res/Resources\$Theme;", "I", "Landroid/util/TypedValue;", "Z"),
                "Z",
            )
        }
        if (name == "obtainStyledAttributes" && ret == "Landroid/content/res/TypedArray;") {
            if (count == 1 && params[0].toString() == "[I") {
                return Triple(
                    "obtainStyledAttributes",
                    listOf("Landroid/content/res/Resources\$Theme;", "[I"),
                    "Landroid/content/res/TypedArray;",
                )
            }
            if (count == 2 && params[0].toString() == "I" && params[1].toString() == "[I") {
                return Triple(
                    "obtainStyledAttributes",
                    listOf("Landroid/content/res/Resources\$Theme;", "I", "[I"),
                    "Landroid/content/res/TypedArray;",
                )
            }
            if (count == 4 &&
                params[0].toString() == "Landroid/util/AttributeSet;" &&
                params[1].toString() == "[I" &&
                params[2].toString() == "I" &&
                params[3].toString() == "I"
            ) {
                return Triple(
                    "obtainStyledAttributes",
                    listOf(
                        "Landroid/content/res/Resources\$Theme;",
                        "Landroid/util/AttributeSet;",
                        "[I",
                        "I",
                        "I",
                    ),
                    "Landroid/content/res/TypedArray;",
                )
            }
        }
        return null
    }

    if (name == "obtainStyledAttributes" && ret == "Landroid/content/res/TypedArray;") {
        if (isSubclassOf(dc, CONTEXT_BASE_TYPES, contextCache) == true) {
            if (count == 1 && params[0].toString() == "[I") {
                return Triple(
                    "obtainStyledAttributes",
                    listOf("Landroid/content/Context;", "[I"),
                    "Landroid/content/res/TypedArray;",
                )
            }
            if (count == 2 && params[0].toString() == "I" && params[1].toString() == "[I") {
                return Triple(
                    "obtainStyledAttributes",
                    listOf("Landroid/content/Context;", "I", "[I"),
                    "Landroid/content/res/TypedArray;",
                )
            }
            if (count == 2 && params[0].toString() == "Landroid/util/AttributeSet;" && params[1].toString() == "[I") {
                return Triple(
                    "obtainStyledAttributes",
                    listOf("Landroid/content/Context;", "Landroid/util/AttributeSet;", "[I"),
                    "Landroid/content/res/TypedArray;",
                )
            }
            if (count == 4 &&
                params[0].toString() == "Landroid/util/AttributeSet;" &&
                params[1].toString() == "[I" &&
                params[2].toString() == "I" &&
                params[3].toString() == "I"
            ) {
                return Triple(
                    "obtainStyledAttributes",
                    listOf(
                        "Landroid/content/Context;",
                        "Landroid/util/AttributeSet;",
                        "[I",
                        "I",
                        "I",
                    ),
                    "Landroid/content/res/TypedArray;",
                )
            }
        }
        return null
    }

    if (dc == "Landroid/graphics/drawable/GradientDrawable;" &&
        name == "setColor" && ret == "V" && count == 1 && params[0].toString() == "I"
    ) {
        return Triple(
            "gradientSetColor",
            listOf("Landroid/graphics/drawable/GradientDrawable;", "I"),
            "V",
        )
    }

    if (dc == "Landroid/graphics/drawable/ColorDrawable;" &&
        name == "setColor" && ret == "V" && count == 1 && params[0].toString() == "I"
    ) {
        return Triple(
            "colorDrawableSetColor",
            listOf("Landroid/graphics/drawable/ColorDrawable;", "I"),
            "V",
        )
    }

    if (ret == "V" && count == 1) {
        val p0 = params[0].toString()
        if (name == "setBackgroundColor" && p0 == "I" && isSubclassOf(dc, VIEW_BASE_TYPES, viewCache) == true) {
            return Triple(
                "setBackgroundColor",
                listOf("Landroid/view/View;", "I"),
                "V",
            )
        }
        if ((name == "setBackground" || name == "setBackgroundDrawable") &&
            p0 == "Landroid/graphics/drawable/Drawable;" &&
            isSubclassOf(dc, VIEW_BASE_TYPES, viewCache) == true
        ) {
            return Triple(
                "setBackground",
                listOf("Landroid/view/View;", "Landroid/graphics/drawable/Drawable;"),
                "V",
            )
        }
        if (name == "setBackgroundResource" && p0 == "I" && isSubclassOf(dc, VIEW_BASE_TYPES, viewCache) == true) {
            return Triple(
                "setBackgroundResource",
                listOf("Landroid/view/View;", "I"),
                "V",
            )
        }
    }

    return null
}

@Suppress("unused")
val themeAndAccentPatch = bytecodePatch(
    name = "Theme and accent color",
    description = "Adds AMOLED pure black dark mode and customizable accent color (presets, Monet, or custom hex).",
    default = false,
) {
    compatibleWith(COMPATIBILITY_ZALO)
    dependsOn(bypassSignaturePatch, settingsPatch)
    extendWith("extensions/zalo.mpe")

    execute {
        registerDynamicSettingPatch("theme_and_accent")

        var themeControllerClass: ClassDef? = null
        var isDarkMethodName: String? = null
        var themedColorMethodName: String? = null

        val contextCache = HashMap<String, Boolean>()
        val viewCache = HashMap<String, Boolean>()
        val batches = ArrayList<ThemeClassBatch>()

        classDefForEach { classDef ->
            val type = classDef.type
            if (themeControllerClass == null && isThemeControllerClass(classDef) == true) {
                for (m in classDef.methods) {
                    if (AccessFlags.PUBLIC.isSet(m.accessFlags) == true &&
                        AccessFlags.STATIC.isSet(m.accessFlags) == true &&
                        AccessFlags.FINAL.isSet(m.accessFlags) == true
                    ) {
                        if (m.returnType == "I" && m.parameterTypes.isEmpty() == true) {
                            isDarkMethodName = m.name
                        } else if (m.returnType == "I" &&
                            m.parameterTypes.size == 2 &&
                            m.parameterTypes[0].toString() == "Landroid/content/Context;" &&
                            m.parameterTypes[1].toString() == "I"
                        ) {
                            themedColorMethodName = m.name
                        }
                    }
                }
                if (isDarkMethodName != null && themedColorMethodName != null) {
                    themeControllerClass = classDef
                }
            }

            if (type.startsWith("Lio/github/huutien113/extension/") == true) {
                return@classDefForEach
            }

            val classItems = ArrayList<ThemeCallSite>()
            for (m in classDef.methods) {
                val impl = m.implementation ?: continue
                val paramTypes = ArrayList<String>(m.parameterTypes.size)
                for (pt in m.parameterTypes) {
                    paramTypes.add(pt.toString())
                }
                val insns = impl.instructions
                for ((idx, insn) in insns.withIndex()) {
                    val op = insn.opcode
                    if (op != Opcode.INVOKE_VIRTUAL && op != Opcode.INVOKE_VIRTUAL_RANGE) {
                        continue
                    }
                    if ((insn is ReferenceInstruction) == false) {
                        continue
                    }
                    val ref = insn.reference
                    if ((ref is MethodReference) == false) {
                        continue
                    }
                    val target = resolveHelperTarget(ref, contextCache, viewCache) ?: continue
                    classItems.add(
                        ThemeCallSite(
                            methodName = m.name,
                            returnType = m.returnType,
                            paramTypes = paramTypes,
                            instructionIndex = idx,
                            helperMethodName = target.first,
                            helperParamTypes = target.second,
                            helperReturnType = target.third,
                        ),
                    )
                }
            }
            if (classItems.isEmpty() == false) {
                batches.add(ThemeClassBatch(classDef = classDef, items = classItems))
            }
        }

        if (themeControllerClass == null || isDarkMethodName == null || themedColorMethodName == null) {
            error("ThemeAndAccent ThemeController not found")
        }

        val helperMutable = mutableClassDefBy(THEME_COLOR_HELPER)
        var darkStubPatched = false
        for (m in helperMutable.methods) {
            if (m.name == "getDarkModeInt" &&
                m.returnType == "I" &&
                m.parameterTypes.isEmpty() == true &&
                m.implementation != null
            ) {
                m.addInstructions(
                    0,
                    """
                    invoke-static {}, ${themeControllerClass.type}->$isDarkMethodName()I
                    move-result v0
                    return v0
                    """.trimIndent(),
                )
                darkStubPatched = true
                break
            }
        }
        if (darkStubPatched == false) {
            error("ThemeColorHelper.getDarkModeInt() not found")
        }

        val tcMutable = mutableClassDefBy(themeControllerClass)
        var themedColorHooked = false
        for (m in tcMutable.methods) {
            if (m.name == themedColorMethodName &&
                m.returnType == "I" &&
                m.parameterTypes.size == 2 &&
                m.parameterTypes[0].toString() == "Landroid/content/Context;" &&
                m.parameterTypes[1].toString() == "I" &&
                m.implementation != null
            ) {
                if (methodLocalCount(m) < 1) {
                    error("ThemeController.themedColor has no local register")
                }
                addEntryWithContinueLabel(
                    m,
                    "cont_themed_color",
                    """
                    invoke-static/range {p0 .. p1}, $THEME_COLOR_HELPER->onThemedColorEnter(Landroid/content/Context;I)Ljava/lang/Integer;
                    move-result-object v0
                    if-eqz v0, :cont_themed_color
                    invoke-virtual {v0}, Ljava/lang/Integer;->intValue()I
                    move-result v0
                    return v0
                    """.trimIndent(),
                )
                addBeforeAllPrimitiveIntReturns(m)
                themedColorHooked = true
                break
            }
        }
        if (themedColorHooked == false) {
            error("ThemeController.themedColor hook failed")
        }

        var replacedCount = 0
        for (batch in batches) {
            val mutCls = mutableClassDefBy(batch.classDef)
            for (item in batch.items) {
                for (m in mutCls.methods) {
                    if (methodMatchesSig(m, item.methodName, item.returnType, item.paramTypes) == false) {
                        continue
                    }
                    val impl = m.implementation ?: continue
                    val insn = impl.instructions[item.instructionIndex]
                    val targetRef = ImmutableMethodReference(
                        THEME_COLOR_HELPER,
                        item.helperMethodName,
                        item.helperParamTypes,
                        item.helperReturnType,
                    )
                    if (insn.opcode == Opcode.INVOKE_VIRTUAL && (insn is FiveRegisterInstruction) == true) {
                        m.replaceInstruction(
                            item.instructionIndex,
                            BuilderInstruction35c(
                                Opcode.INVOKE_STATIC,
                                insn.registerCount,
                                insn.registerC,
                                insn.registerD,
                                insn.registerE,
                                insn.registerF,
                                insn.registerG,
                                targetRef,
                            ),
                        )
                        replacedCount = replacedCount + 1
                    } else if (insn.opcode == Opcode.INVOKE_VIRTUAL_RANGE && (insn is RegisterRangeInstruction) == true) {
                        m.replaceInstruction(
                            item.instructionIndex,
                            BuilderInstruction3rc(
                                Opcode.INVOKE_STATIC_RANGE,
                                insn.startRegister,
                                insn.registerCount,
                                targetRef,
                            ),
                        )
                        replacedCount = replacedCount + 1
                    }
                    break
                }
            }
        }

        if (replacedCount == 0) {
            error("ThemeAndAccent replaced 0 call sites")
        }

        val mainAppMutable = mutableClassDefBy("Lcom/zing/zalo/MainApplication;")
        var appOnCreateHooked = false
        for (m in mainAppMutable.methods) {
            if (m.name == "onCreate" &&
                m.returnType == "V" &&
                m.parameterTypes.isEmpty() == true &&
                m.implementation != null
            ) {
                m.addInstruction(
                    0,
                    "invoke-static/range {p0 .. p0}, $THEME_COLOR_HELPER->install(Ljava/lang/Object;)V",
                )
                appOnCreateHooked = true
                break
            }
        }
        if (appOnCreateHooked == false) {
            error("ThemeAndAccent: MainApplication.onCreate()V not found")
        }

        val zomBgDef = classDefByOrNull("Lcom/zing/zalo/zinstant/zom/properties/ZOMBackground;")
        if (zomBgDef != null) {
            val zomBgMut = mutableClassDefBy(zomBgDef)
            for (m in zomBgMut.methods) {
                if (m.name == "updateData" && m.returnType == "V" && m.implementation != null) {
                    addBeforeAllVoidReturns(
                        m,
                        "invoke-static/range {p0 .. p0}, $THEME_COLOR_HELPER->onZomBackgroundUpdated(Ljava/lang/Object;)V",
                    )
                }
            }
        }

        val zomZarcelDef = classDefByOrNull("Lcom/zing/zalo/zinstant/zom/properties/ZOMBackground__Zarcel;")
        if (zomZarcelDef != null) {
            val zomZarcelMut = mutableClassDefBy(zomZarcelDef)
            for (m in zomZarcelMut.methods) {
                if (m.name == "createFromSerialized" &&
                    m.returnType == "V" &&
                    m.parameterTypes.size >= 1 &&
                    m.parameterTypes[0].toString() == "Lcom/zing/zalo/zinstant/zom/properties/ZOMBackground;" &&
                    m.implementation != null
                ) {
                    addBeforeAllVoidReturns(
                        m,
                        "invoke-static/range {p0 .. p0}, $THEME_COLOR_HELPER->onZomBackgroundUpdated(Ljava/lang/Object;)V",
                    )
                }
            }
        }
    }
}
