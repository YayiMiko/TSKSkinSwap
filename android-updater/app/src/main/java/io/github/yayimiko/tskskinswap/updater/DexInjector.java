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
        List<Method> directMethods = new ArrayList<>();
        boolean constructorFound = false;
        for (Method method : source.getDirectMethods()) {
            if ("<init>".equals(method.getName()) && method.getParameterTypes().isEmpty()) {
                directMethods.add(rewriteConstructor(method));
                constructorFound = true;
            } else {
                directMethods.add(method);
            }
        }
        if (!constructorFound) {
            throw new IllegalArgumentException("Unity 启动入口没有预期的构造函数");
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
                source.getVirtualMethods());
    }

    private static Method rewriteConstructor(Method method) {
        MethodImplementation implementation = method.getImplementation();
        if (implementation == null || implementation.getRegisterCount() < 2) {
            throw new IllegalArgumentException("Unity 构造函数结构不受支持");
        }
        if (!implementation.getTryBlocks().isEmpty()) {
            throw new IllegalArgumentException("Unity 构造函数包含未知异常结构");
        }
        List<Instruction> instructions = new ArrayList<>();
        for (Instruction instruction : implementation.getInstructions()) {
            if (instruction.getOpcode() == Opcode.CONST_STRING
                    || instruction.getOpcode() == Opcode.CONST_STRING_JUMBO) {
                Object reference = ((ReferenceInstruction) instruction).getReference();
                if (reference instanceof StringReference
                        && "frida-gadget".equals(((StringReference) reference).getString())) {
                    return method;
                }
            }
        }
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
