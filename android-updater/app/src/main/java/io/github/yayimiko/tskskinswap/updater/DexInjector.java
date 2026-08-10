package io.github.yayimiko.tskskinswap.updater;

import org.jf.dexlib2.AccessFlags;
import org.jf.dexlib2.Opcodes;
import org.jf.dexlib2.Opcode;
import org.jf.dexlib2.dexbacked.DexBackedDexFile;
import org.jf.dexlib2.iface.ClassDef;
import org.jf.dexlib2.iface.Method;
import org.jf.dexlib2.iface.MethodImplementation;
import org.jf.dexlib2.iface.instruction.Instruction;
import org.jf.dexlib2.iface.instruction.ReferenceInstruction;
import org.jf.dexlib2.iface.reference.MethodReference;
import org.jf.dexlib2.iface.reference.StringReference;
import org.jf.dexlib2.immutable.ImmutableMethod;
import org.jf.dexlib2.immutable.ImmutableMethodImplementation;
import org.jf.dexlib2.immutable.instruction.ImmutableInstruction;
import org.jf.dexlib2.immutable.instruction.ImmutableInstruction10x;
import org.jf.dexlib2.immutable.instruction.ImmutableInstruction21c;
import org.jf.dexlib2.immutable.instruction.ImmutableInstruction35c;
import org.jf.dexlib2.immutable.reference.ImmutableMethodReference;
import org.jf.dexlib2.immutable.reference.ImmutableStringReference;
import org.jf.dexlib2.writer.io.MemoryDataStore;
import org.jf.dexlib2.writer.pool.DexPool;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class DexInjector {
    private static final String TARGET_CLASS = "Lcom/unity3d/player/UnityPlayerActivity;";
    private static final String GADGET_NAME = "frida-gadget";

    private DexInjector() {}

    static byte[] inject(byte[] source) throws Exception {
        DexBackedDexFile dex = DexBackedDexFile.fromInputStream(
                Opcodes.forApi(28), new ByteArrayInputStream(source));
        DexPool output = new DexPool(dex.getOpcodes());
        boolean found = false;
        for (ClassDef classDef : dex.getClasses()) {
            if (TARGET_CLASS.equals(classDef.getType())) {
                output.internClass(rewriteClass(classDef));
                found = true;
            } else {
                output.internClass(classDef);
            }
        }
        if (!found) {
            throw new IllegalArgumentException("官方 APK 中没有找到 Unity 启动入口");
        }
        MemoryDataStore store = new MemoryDataStore();
        output.writeTo(store);
        byte[] result = new byte[store.getSize()];
        System.arraycopy(store.getData(), 0, result, 0, store.getSize());
        return result;
    }

    private static ClassDef rewriteClass(ClassDef source) {
        List<Method> directMethods = new ArrayList<>();
        boolean initializerFound = false;
        boolean injected = false;

        for (Method original : source.getDirectMethods()) {
            Method method = stripLegacyInjection(original);
            if ("<clinit>".equals(method.getName())) {
                initializerFound = true;
                if (containsMarker(method)) {
                    injected = true;
                } else if (method.getImplementation() != null
                        && method.getImplementation().getTryBlocks().isEmpty()) {
                    method = prependInjection(method, Math.max(
                            1, method.getImplementation().getRegisterCount()));
                    injected = true;
                }
            }
            directMethods.add(method);
        }

        if (!initializerFound) {
            directMethods.add(createStaticInitializer(source.getType()));
            injected = true;
        }

        List<Method> virtualMethods = new ArrayList<>();
        for (Method method : source.getVirtualMethods()) {
            virtualMethods.add(stripLegacyInjection(method));
        }

        if (!injected) {
            throw new IllegalArgumentException("当前游戏版本暂不受支持，请更新本更新器后重试");
        }
        return new org.jf.dexlib2.immutable.ImmutableClassDef(
                source.getType(),
                source.getAccessFlags(),
                source.getSuperclass(),
                source.getInterfaces(),
                source.getSourceFile(),
                source.getAnnotations(),
                source.getStaticFields(),
                source.getInstanceFields(),
                directMethods,
                virtualMethods);
    }

    private static Method createStaticInitializer(String definingClass) {
        List<Instruction> instructions = injectionInstructions();
        instructions.add(new ImmutableInstruction10x(Opcode.RETURN_VOID));
        return new ImmutableMethod(
                definingClass,
                "<clinit>",
                Collections.emptyList(),
                "V",
                AccessFlags.STATIC.getValue() | AccessFlags.CONSTRUCTOR.getValue(),
                Collections.emptySet(),
                Collections.emptySet(),
                new ImmutableMethodImplementation(
                        1, instructions, Collections.emptyList(), Collections.emptyList()));
    }

    private static Method prependInjection(Method method, int registerCount) {
        MethodImplementation implementation = method.getImplementation();
        List<Instruction> instructions = injectionInstructions();
        for (Instruction instruction : implementation.getInstructions()) {
            instructions.add(ImmutableInstruction.of(instruction));
        }
        return replaceImplementation(method, registerCount, instructions);
    }

    private static Method stripLegacyInjection(Method method) {
        MethodImplementation implementation = method.getImplementation();
        if (implementation == null || "<clinit>".equals(method.getName())) {
            return method;
        }
        List<Instruction> original = new ArrayList<>();
        for (Instruction instruction : implementation.getInstructions()) {
            original.add(instruction);
        }
        int markerIndex = -1;
        for (int index = 0; index + 1 < original.size(); index++) {
            if (isGadgetString(original.get(index)) && isLoadLibrary(original.get(index + 1))) {
                markerIndex = index;
                break;
            }
        }
        if (markerIndex < 0) {
            return method;
        }
        if (!implementation.getTryBlocks().isEmpty()) {
            throw new IllegalArgumentException("旧版 MOD 无法直接更新，请重新安装官方版后重试");
        }
        List<Instruction> cleaned = new ArrayList<>();
        for (int index = 0; index < original.size(); index++) {
            if (index == markerIndex || index == markerIndex + 1) {
                continue;
            }
            cleaned.add(ImmutableInstruction.of(original.get(index)));
        }
        return replaceImplementation(method, implementation.getRegisterCount(), cleaned);
    }

    private static Method replaceImplementation(
            Method method, int registerCount, List<Instruction> instructions) {
        return new ImmutableMethod(
                method.getDefiningClass(),
                method.getName(),
                method.getParameters(),
                method.getReturnType(),
                method.getAccessFlags(),
                method.getAnnotations(),
                method.getHiddenApiRestrictions(),
                new ImmutableMethodImplementation(
                        registerCount,
                        instructions,
                        Collections.emptyList(),
                        Collections.emptyList()));
    }

    private static List<Instruction> injectionInstructions() {
        List<Instruction> instructions = new ArrayList<>();
        instructions.add(new ImmutableInstruction21c(
                Opcode.CONST_STRING, 0, new ImmutableStringReference(GADGET_NAME)));
        instructions.add(new ImmutableInstruction35c(
                Opcode.INVOKE_STATIC,
                1,
                0,
                0,
                0,
                0,
                0,
                new ImmutableMethodReference(
                        "Ljava/lang/System;",
                        "loadLibrary",
                        Collections.singletonList("Ljava/lang/String;"),
                        "V")));
        return instructions;
    }

    private static boolean containsMarker(Method method) {
        MethodImplementation implementation = method.getImplementation();
        if (implementation == null) {
            return false;
        }
        for (Instruction instruction : implementation.getInstructions()) {
            if (isGadgetString(instruction)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isGadgetString(Instruction instruction) {
        if (instruction.getOpcode() != Opcode.CONST_STRING
                && instruction.getOpcode() != Opcode.CONST_STRING_JUMBO) {
            return false;
        }
        Object reference = ((ReferenceInstruction) instruction).getReference();
        return reference instanceof StringReference
                && GADGET_NAME.equals(((StringReference) reference).getString());
    }

    private static boolean isLoadLibrary(Instruction instruction) {
        if (instruction.getOpcode() != Opcode.INVOKE_STATIC
                && instruction.getOpcode() != Opcode.INVOKE_STATIC_RANGE) {
            return false;
        }
        Object reference = ((ReferenceInstruction) instruction).getReference();
        if (!(reference instanceof MethodReference)) {
            return false;
        }
        MethodReference method = (MethodReference) reference;
        return "Ljava/lang/System;".equals(method.getDefiningClass())
                && "loadLibrary".equals(method.getName());
    }
}
