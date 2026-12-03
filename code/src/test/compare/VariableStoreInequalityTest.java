/*
 * Copyright 2026 Vest <Vest@users.noreply.github.com>
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 *
 * This library is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with this library; if not, write to the Free Software
 * Foundation, Inc., 59 Temple Place, Suite 330, Boston, MA 02111-1307 USA
 */
package compare;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import pcgen.base.format.ArrayFormatManager;
import pcgen.base.format.NumberManager;
import pcgen.base.format.StringManager;
import pcgen.base.formula.base.ImplementedScope;
import pcgen.base.formula.base.ScopeInstance;
import pcgen.base.formula.base.VarScoped;
import pcgen.base.formula.base.VariableID;
import pcgen.base.formula.inst.SimpleImplementedScope;
import pcgen.base.formula.inst.SimpleScopeInstance;
import pcgen.base.formula.inst.SimpleVariableStore;
import pcgen.base.test.InequalityTester;
import pcgen.cdom.formula.MonitorableVariableStore;
import pcgen.cdom.formula.scope.GlobalPCScope;
import pcgen.cdom.formula.scope.GlobalPCVarScoped;
import pcgen.core.PObject;
import pcgen.core.Race;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Tests that save/restore comparisons inspect variable values across recreated scopes. */
class VariableStoreInequalityTest
{

	private final InequalityTester tester = InequalityTesterInst.getInstance();

	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void emptyStoresCompareEqual(boolean monitorable)
	{
		assertNull(tester.testEquality(store(monitorable), store(monitorable), "character"));
	}

	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void equivalentScopesAndCaseInsensitiveNamesCompareEqual(boolean monitorable)
	{
		SimpleVariableStore original = store(monitorable);
		SimpleVariableStore restored = store(monitorable);
		VariableID<Number> first = number(globalScope(), "Score");
		VariableID<Number> second = number(globalScope(), "SCORE");
		assertNotEquals(first, second, "The fixture must use independently created scopes");
		original.put(first, 17);
		restored.put(second, 17);
		assertNull(tester.testEquality(original, restored, "character"));
	}

	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void changedValueReportsVariableAndLocation(boolean monitorable)
	{
		SimpleVariableStore original = store(monitorable);
		SimpleVariableStore restored = store(monitorable);
		original.put(number(globalScope(), "Score"), 17);
		restored.put(number(globalScope(), "Score"), 18);
		String difference = tester.testEquality(original, restored, "character");
		assertTrue(difference != null && difference.contains("Score")
			&& difference.contains("character"), () -> "Expected a useful difference, got: " + difference);
	}

	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void missingAndExtraVariablesAreDetected(boolean monitorable)
	{
		SimpleVariableStore original = store(monitorable);
		SimpleVariableStore restored = store(monitorable);
		original.put(number(globalScope(), "Score"), 17);
		assertDifferent(original, restored);
		assertDifferent(restored, original);
		restored.put(number(globalScope(), "Other"), 17);
		assertDifferent(original, restored);
	}

	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void formatChangesAreDetected(boolean monitorable)
	{
		SimpleVariableStore original = store(monitorable);
		SimpleVariableStore restored = store(monitorable);
		original.put(number(globalScope(), "Score"), 17);
		restored.put(new VariableID<>(globalScope(), new StringManager(), "Score"), "17");
		assertDifferent(original, restored);
	}

	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void localOwnersKeepSameNamedVariablesSeparate(boolean monitorable)
	{
		SimpleVariableStore original = store(monitorable);
		SimpleVariableStore restored = store(monitorable);
		original.put(number(localScope("Elf"), "Score"), 17);
		original.put(number(localScope("Human"), "Score"), 18);
		restored.put(number(localScope("Human"), "Score"), 18);
		restored.put(number(localScope("Elf"), "Score"), 17);
		assertNull(tester.testEquality(original, restored, "character"));
		SimpleVariableStore swapped = store(monitorable);
		swapped.put(number(localScope("Elf"), "Score"), 18);
		swapped.put(number(localScope("Human"), "Score"), 17);
		assertDifferent(original, swapped);
	}

	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void differentScopeNamesAreDetected(boolean monitorable)
	{
		SimpleVariableStore original = store(monitorable);
		SimpleVariableStore restored = store(monitorable);
		Race owner = new Race();
		owner.setName("Elf");
		original.put(number(new SimpleScopeInstance(new SimpleImplementedScope("First", false), owner),
			"Score"), 17);
		restored.put(number(new SimpleScopeInstance(new SimpleImplementedScope("Second", false), owner),
			"Score"), 17);
		assertDifferent(original, restored);
	}

	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void arraysCompareByContentAndPreserveOrder(boolean monitorable)
	{
		SimpleVariableStore original = store(monitorable);
		SimpleVariableStore restored = store(monitorable);
		ArrayFormatManager<String> format = new ArrayFormatManager<>(new StringManager(), '|', ',');
		VariableID<String[]> first = new VariableID<>(globalScope(), format, "Choices");
		VariableID<String[]> second = new VariableID<>(globalScope(), format, "Choices");
		original.put(first, new String[]{"Elf", "Human"});
		restored.put(second, new String[]{"Elf", "Human"});
		assertNull(tester.testEquality(original, restored, "character"));
		restored.put(second, new String[]{"Human", "Elf"});
		assertDifferent(original, restored);
	}

	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void equalLocalOwnersUnderDifferentParentsAreDistinct(boolean monitorable)
	{
		SimpleVariableStore original = store(monitorable);
		SimpleVariableStore restored = store(monitorable);
		SimpleVariableStore otherParent = store(monitorable);
		ScopeInstance first = nestedScope("FirstParent");
		ScopeInstance equivalent = nestedScope("FirstParent");
		ScopeInstance different = nestedScope("SecondParent");
		assertEquals(first.getOwningObject(first.getImplementedScope()),
			different.getOwningObject(different.getImplementedScope()),
			"Local owner equality alone must not distinguish these scopes");
		original.put(number(first, "Score"), 17);
		restored.put(number(equivalent, "Score"), 17);
		otherParent.put(number(different, "Score"), 17);
		assertNull(tester.testEquality(original, restored, "character"));
		assertDifferent(original, otherParent);
	}

	/** Builds equal local owners with separately identifiable parent scopes. */
	private static ScopeInstance nestedScope(String parentKey)
	{
		SimpleImplementedScope parentScope = new SimpleImplementedScope("Parent", false);
		SimpleImplementedScope childScope = new SimpleImplementedScope("Child", false);
		childScope.drawsFrom(parentScope);
		Race parent = new Race();
		parent.setName(parentKey);
		ScopedObject child = new ScopedObject(parent);
		child.setName("Child");
		return new SimpleScopeInstance(childScope, child);
	}

	/** Retains PObject's key-based equality while providing a distinct parent for variable lookup. */
	private static final class ScopedObject extends PObject
	{
		private final Race parent;

		private ScopedObject(Race parent)
		{
			this.parent = parent;
		}

		@Override
		public VarScoped getProviderFor(ImplementedScope scope)
		{
			return scope.getName().equals("Parent") ? parent : this;
		}
	}

	/** Requires inequality in both directions, regardless of hash-map iteration order. */
	private void assertDifferent(SimpleVariableStore original, SimpleVariableStore restored)
	{
		assertNotNull(tester.testEquality(original, restored, "character"), "Different stores must be rejected");
		assertNotNull(tester.testEquality(restored, original, "character"), "Comparison must be symmetric");
	}

	private static SimpleVariableStore store(boolean monitorable)
	{
		return monitorable ? new MonitorableVariableStore() : new SimpleVariableStore();
	}

	private static ScopeInstance globalScope()
	{
		return new SimpleScopeInstance(new GlobalPCScope(), new GlobalPCVarScoped("PC"));
	}

	private static ScopeInstance localScope(String key)
	{
		Race race = new Race();
		race.setName(key);
		return new SimpleScopeInstance(new SimpleImplementedScope("Race", false), race);
	}

	private static VariableID<Number> number(ScopeInstance scope, String name)
	{
		return new VariableID<>(scope, new NumberManager(), name);
	}
}
