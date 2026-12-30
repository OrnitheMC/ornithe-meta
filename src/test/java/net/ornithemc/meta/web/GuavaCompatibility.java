/*
 * Copyright (c) 2019 FabricMC
 *
 * Modifications copyright (c) 2022 OrnitheMC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package net.ornithemc.meta.web;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Check the legacy Guava call sites reported in #14 against a candidate jar.
 * Resolve the exact JVM descriptors, including return types, without invoking the methods.
 */
public class GuavaCompatibility {

	public static void main(String[] args) throws Exception {
		if (args.length == 0) {
			throw new IllegalArgumentException("Expected one or more Guava jar paths");
		}

		boolean compatible = true;
		for (String jar : args) {
			Path path = Paths.get(jar);
			if (!Files.isRegularFile(path)) {
				throw new IllegalArgumentException("Expected a Guava jar: " + jar);
			}
			// Never resolve a missing class from another candidate or the build classpath.
			try (URLClassLoader loader = new URLClassLoader(new URL[] { path.toUri().toURL() }, null)) {
				System.out.println(jar);
				boolean passed = check(loader, "collect.Iterators", "emptyIterator",
						"()Lcom/google/common/collect/UnmodifiableIterator;");
				passed &= check(loader, "base.Objects", "firstNonNull",
						"(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;");
				passed &= check(loader, "base.Objects", "toStringHelper",
						"(Ljava/lang/Object;)Lcom/google/common/base/Objects$ToStringHelper;");
				passed &= check(loader, "util.concurrent.Futures", "addCallback",
						"(Lcom/google/common/util/concurrent/ListenableFuture;Lcom/google/common/util/concurrent/FutureCallback;)V");
				passed &= check(loader, "util.concurrent.Futures", "immediateFailedCheckedFuture",
						"(Ljava/lang/Exception;)Lcom/google/common/util/concurrent/CheckedFuture;");
				if (passed) {
					System.out.println("  All calls resolved");
				}
				compatible &= passed;
			}
		}
		if (!compatible) {
			System.exit(1);
		}
	}

	private static boolean check(ClassLoader loader, String owner, String name, String descriptor) {
		try {
			Class<?> type = loader.loadClass("com.google.common." + owner);
			// Resolve signature types in this jar's loader even on Java 8.
			MethodHandles.publicLookup().in(type).findStatic(type, name,
					MethodType.fromMethodDescriptorString(descriptor, loader));
			return true;
		} catch (ReflectiveOperationException | TypeNotPresentException e) {
			System.out.println("  Cannot link " + owner + "." + name + descriptor + " (" + e.getClass().getSimpleName() + ")");
			return false;
		}
	}
}
