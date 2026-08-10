package io.github.yayimiko.tskskinswap.updater;

import org.jf.dexlib2.Opcodes;
import org.jf.dexlib2.Opcode;
import org.jf.dexlib2.dexbacked.DexBackedDexFile;
import org.jf.dexlib2.iface.ClassDef;
import org.jf.dexlib2.iface.Method;
import org.jf.dexlib2.iface.MethodImplementation;
import org.jf.dexlib2.iface.instruction.Instruction;
import org.jf.dexlib2.iface.instruction.ReferenceInstruction;
import org.jf.dexlib2.iface.reference.StringReference;
import org.jf.dexlib2.immutable.ImmutableMethod;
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
        if (containsMarker(source)) {
            return source;
        }
        List<Method> directMethods = new ArrayList<>();
        boolean injected = false;
        for (Method method : source.getDirectMethods()) {
            if (!injected
                    && "<init>".equals(method.getName())
                    && method.getParameterTypes().isEmpty()
                    && canInject(method)) {
                directMethods.add(rewriteMethod(method));
                injected = true;
            } else {
                directMethods.add(method);
            }
        }

        List<Method> virtualMethods = new ArrayList<>();
        for (Method method : source.getVirtualMethods()) {
            if (!injected && isOnCreate(method) && canInject(method)) {
                virtualMethods.add(rewriteMethod(method));
                injected = true;
            } else {
                virtualMethods.add(method);
            }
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

    private static boolean containsMarker(ClassDef source) {
        for (Method method : source.getMethods()) {
            MethodImplementation implementation = method.getImplementation();
            if (implementation == null) {
                continue;
            }
            for (Instruction instruction : implementation.getInstructions()) {
                if (instruction.getOpcode() != Opcode.CONST_STRING
                        && instruction.getOpcode() != Opcode.CONST_STRING_JUMBO) {
                    continue;
                }
                Object reference = ((ReferenceInstruction) instruction).getReference();
                if (reference instanceof StringReference
                        && "frida-gadget".equals(((StringReference) reference).getString())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isOnCreate(Method method) {
        return "onCreate".equals(method.getName())
                && method.getParameterTypes().size() == 1
                && "Landroid/os/Bundle;".contentEquals(method.getParameterTypes().get(0))
                && "V".equals(method.getReturnType());
    }

    private static boolean canInject(Method method) {
        MethodImplementation implementation = method.getImplementation();
        if (implementation == null || !implementation.getTryBlocks().isEmpty()) {
            return false;
        }
        int parameterRegisters = (method.getAccessFlags() & 0x8) == 0 ? 1 : 0;
        for (CharSequence parameter : method.getParameterTypes()) {
            parameterRegisters += "J".contentEquals(parameter) || "D".contentEquals(parameter) ? 2 : 1;
        }
        return implementation.getRegisterCount() > parameterRegisters;
    }

    private static Method rewriteMethod(Method method) {
        MethodImplementation implementation = method.getImplementation();
        List<Instruction> instructions = new ArrayList<>();
        instructions.add(new ImmutableInstruction21c(
                Opcode.CONST_STRING, 0, new ImmutableStringReference("frida-gadget")));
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
        for (Instruction instruction : implementation.getInstructions()) {
            instructions.add(org.jf.dexlib2.immutable.instruction.ImmutableInstruction.of(instruction));
        }
        MethodImplementation replacement = new org.jf.dexlib2.immutable.ImmutableMethodImplementation(
                implementation.getRegisterCount(), instructions, Collections.emptyList(), Collections.emptyList());
        return new ImmutableMethod(
                method.getDefiningClass(),
                method.getName(),
                method.getParameters(),
                method.getReturnType(),
                method.getAccessFlags(),
                method.getAnnotations(),
                method.getHiddenApiRestrictions(),
                replacement);
    }
}
