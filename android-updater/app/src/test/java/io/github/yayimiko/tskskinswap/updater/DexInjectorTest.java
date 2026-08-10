package io.github.yayimiko.tskskinswap.updater;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import org.jf.dexlib2.Opcodes;
import org.jf.dexlib2.dexbacked.DexBackedDexFile;
import org.jf.dexlib2.iface.ClassDef;
import org.jf.dexlib2.iface.Method;
import org.jf.dexlib2.iface.instruction.Instruction;
import org.jf.dexlib2.iface.instruction.ReferenceInstruction;
import org.jf.dexlib2.iface.reference.StringReference;
import org.junit.Assume;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;

public class DexInjectorTest {
    @Test
    public void injectsUnityConstructorExactlyOnce() throws Exception {
        String sample = System.getProperty("tskskinswap.sampleDex");
        Assume.assumeTrue(sample != null && Files.isRegularFile(Path.of(sample)));
        byte[] original = Files.readAllBytes(Path.of(sample));
        byte[] once = DexInjector.inject(original);
        byte[] twice = DexInjector.inject(once);
        assertNotEquals(0, once.length);
        assertNotEquals(0, twice.length);
        assertEquals(1, countMarker(twice));
    }

    private int countMarker(byte[] dexBytes) throws Exception {
        DexBackedDexFile dex = DexBackedDexFile.fromInputStream(
                Opcodes.forApi(28), new ByteArrayInputStream(dexBytes));
        int count = 0;
        for (ClassDef classDef : dex.getClasses()) {
            if (!"Lcom/unity3d/player/UnityPlayerActivity;".equals(classDef.getType())) {
                continue;
            }
            for (Method method : classDef.getDirectMethods()) {
                if (!"<init>".equals(method.getName()) || method.getImplementation() == null) {
                    continue;
                }
                for (Instruction instruction : method.getImplementation().getInstructions()) {
                    if (instruction instanceof ReferenceInstruction) {
                        Object reference = ((ReferenceInstruction) instruction).getReference();
                        if (reference instanceof StringReference
                                && "frida-gadget".equals(((StringReference) reference).getString())) {
                            count++;
                        }
                    }
                }
            }
        }
        return count;
    }
}
