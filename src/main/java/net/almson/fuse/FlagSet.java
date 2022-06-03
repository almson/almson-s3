package net.almson.fuse;

import java.util.AbstractSet;
import java.util.Collection;
import java.util.ConcurrentModificationException;
import java.util.Iterator;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Customized version of EnumSet for flags. Offers:
 * <ul>
 *   <li> Converts from int via {@link FlagSet#of(long, java.lang.Class)}
 *   <li> Converts to int via {@link #intValue} and {@link #longValue}.
 *   <li> {@link FlagSet#none()} produces an unmodifiable empty FlagSet (and doesn't need a class)
 * </ul>
 * @param <E> an Enum which declares flags. 
 *      There must be no more than 64 values (32 for 32-bit flag fields).
 *      The values convert to flags via {@code (1 << value.ordinal())}.
 * @author Josh Bloch
 * @author Aleksandr Dubinsky
 */
public class FlagSet<E extends Enum<E>> extends AbstractSet<E> {
    
    private static final Map<Class<?>, Enum<?>[]> UNIVERSES = new ConcurrentHashMap<>();
    private static final Enum<?>[] EMPTY_UNIVERSE = {};
    private static final FlagSet<?> EMPTY_FLAGSET = new FlagSet<>(null, 0);

    /**
     * The class of all the elements of this set.
     */
    private final Class<E> elementType;

    /**
     * All of the values comprising E.  (Cached for performance.)
     */
    private final Enum<?>[] universe;
    
    private final boolean is64bit;
    
    /**
     * Bit vector representation of this set.  The 2^k bit indicates the
     * presence of universe[k] in this set.
     */
    private long elements = 0L;

    public FlagSet(FlagSet<E> other) {
        if (other == EMPTY_FLAGSET) throw new UnsupportedOperationException("Can't clone FlagSet.none()");
        this.elementType = other.elementType;
        this.universe    = other.universe;
        this.is64bit     = other.is64bit;
        this.elements    = other.elements;
    }
    
    public FlagSet(Class<E> elementType, FlagSet<E> other) {
        this(elementType, other.elements);
    }

    FlagSet(Class<E> elementType) {
        this.elementType = elementType;
        this.universe    = elementType != null ? getUniverse(elementType) : EMPTY_UNIVERSE;
        if (this.universe.length > 64)
            throw new IllegalArgumentException("Cannot make a flag set with more than 64 flags.");
        this.is64bit     = universe.length > 32;
    }
    
    FlagSet(Class<E> elementType, long elements) {
        this(elementType);
        this.elements = elements;
    }
    
    public static <E extends Enum<E>> FlagSet<E> of(E... elements) {
        if (elements.length == 0)
            return (FlagSet<E>) EMPTY_FLAGSET;
        var clazz = (Class<E>)elements[0].getDeclaringClass();
        var fs = new FlagSet<E>(clazz);
        for (var element : elements)
            fs.add(element);
        return fs;
    }
    
    public static <E extends Enum<E>> FlagSet<E> of(long elements, Class<E> elementType) {
        return new FlagSet<>(elementType, elements);
    }
    
    public static <E extends Enum<E>> FlagSet<E> none() {
        return (FlagSet<E>) EMPTY_FLAGSET;
    }

    void addRange(E from, E to) {
        if (this == EMPTY_FLAGSET) throw new UnsupportedOperationException("Can't add to FlagSet.none()");
        elements = (-1L >>>  (from.ordinal() - to.ordinal() - 1)) << from.ordinal();
    }

    void addAll() {
        if (this == EMPTY_FLAGSET) throw new UnsupportedOperationException("Can't add to FlagSet.none()");
        if (universe.length != 0)
            elements = -1L >>> -universe.length;
    }

    void complement() {
        if (this == EMPTY_FLAGSET) throw new UnsupportedOperationException("Can't add to FlagSet.none()");
        if (universe.length != 0) {
            elements = ~elements;
            elements &= -1L >>> -universe.length;  // Mask unused bits
        }
    }

    /**
     * Returns an iterator over the elements contained in this set.  The
     * iterator traverses the elements in their <i>natural order</i> (which is
     * the order in which the enum constants are declared). The returned
     * Iterator is a "snapshot" iterator that will never throw {@link
     * ConcurrentModificationException}; the elements are traversed as they
     * existed when this call was invoked.
     *
     * @return an iterator over the elements contained in this set
     */
    public @Override Iterator<E> iterator() {
        return new FlagSetIterator<>();
    }

    private class FlagSetIterator<E extends Enum<E>> implements Iterator<E> {
        /**
         * A bit vector representing the elements in the set not yet
         * returned by this iterator.
         */
        long unseen;

        /**
         * The bit representing the last element returned by this iterator
         * but not removed, or zero if no such element exists.
         */
        long lastReturned = 0;

        FlagSetIterator() {
            unseen = elements;
        }

        public @Override boolean hasNext() {
            return unseen != 0;
        }

        @SuppressWarnings("unchecked")
        public @Override E next() {
            if (unseen == 0)
                throw new NoSuchElementException();
            lastReturned = unseen & -unseen;
            unseen -= lastReturned;
            return (E) universe[Long.numberOfTrailingZeros(lastReturned)];
        }

        public @Override void remove() {
            if (lastReturned == 0)
                throw new IllegalStateException();
            elements &= ~lastReturned;
            lastReturned = 0;
        }
    }

    /**
     * Returns the number of elements in this set.
     *
     * @return the number of elements in this set
     */
    public @Override int size() {
        return Long.bitCount(elements);
    }

    /**
     * Returns {@code true} if this set contains no elements.
     *
     * @return {@code true} if this set contains no elements
     */
    public @Override boolean isEmpty() {
        return elements == 0;
    }

    /**
     * Returns {@code true} if this set contains the specified element.
     *
     * @param e element to be checked for containment in this collection
     * @return {@code true} if this set contains the specified element
     */
    public @Override boolean contains(Object e) {
        if (e == null || !(e instanceof Enum eEnum))
            return false;
        Class<?> eClass = eEnum.getDeclaringClass();
        if (eClass != elementType)
            return false;
        return this.contains((E)e);
    }
    
    public boolean contains(E e) {
        if (e == null)
            return false;
        return (elements & (1L << e.ordinal())) != 0;
    }

    // Modification Operations

    /**
     * Adds the specified element to this set if it is not already present.
     *
     * @param e element to be added to this set
     * @return {@code true} if the set changed as a result of the call
     *
     * @throws NullPointerException if {@code e} is null
     */
    public @Override boolean add(E e) {
        if (this == EMPTY_FLAGSET) throw new UnsupportedOperationException("Can't add to FlagSet.none()");
        long oldElements = elements;
        elements |= (1L << e.ordinal());
        return elements != oldElements;
    }

    /**
     * Removes the specified element from this set if it is present.
     *
     * @param e element to be removed from this set, if present
     * @return {@code true} if the set contained the specified element
     */
    public @Override boolean remove(Object e) {
        if (e == null || !(e instanceof Enum eEnum))
            return false;
        Class<?> eClass = eEnum.getDeclaringClass();
        if (eClass != elementType)
            return false;

        long oldElements = elements;
        elements &= ~(1L << eEnum.ordinal());
        return elements != oldElements;
    }

    // Bulk Operations

    /**
     * Returns {@code true} if this set contains all of the elements
     * in the specified collection.
     *
     * @param c collection to be checked for containment in this set
     * @return {@code true} if this set contains all of the elements
     *        in the specified collection
     * @throws NullPointerException if the specified collection is null
     */
    public @Override boolean containsAll(Collection<?> c) {
        if (!(c instanceof FlagSet<?> es))
            return super.containsAll(c);

        if (es.elementType != elementType)
            return es.isEmpty();

        return (es.elements & ~elements) == 0;
    }

    /**
     * Adds all of the elements in the specified collection to this set.
     *
     * @param c collection whose elements are to be added to this set
     * @return {@code true} if this set changed as a result of the call
     * @throws NullPointerException if the specified collection or any
     *     of its elements are null
     */
    public @Override boolean addAll(Collection<? extends E> c) {
        if (this == EMPTY_FLAGSET) throw new UnsupportedOperationException("Can't add to FlagSet.none()");
        if (!(c instanceof FlagSet<?> es))
            return super.addAll(c);

        if (es.elementType != elementType) {
            if (es.isEmpty())
                return false;
            else
                throw new ClassCastException(
                    es.elementType + " != " + elementType);
        }

        long oldElements = elements;
        elements |= es.elements;
        return elements != oldElements;
    }

    /**
     * Removes from this set all of its elements that are contained in
     * the specified collection.
     *
     * @param c elements to be removed from this set
     * @return {@code true} if this set changed as a result of the call
     * @throws NullPointerException if the specified collection is null
     */
    public @Override boolean removeAll(Collection<?> c) {
        if (!(c instanceof FlagSet<?> es))
            return super.removeAll(c);

        if (es.elementType != elementType)
            return false;

        long oldElements = elements;
        elements &= ~es.elements;
        return elements != oldElements;
    }

    /**
     * Retains only the elements in this set that are contained in the
     * specified collection.
     *
     * @param c elements to be retained in this set
     * @return {@code true} if this set changed as a result of the call
     * @throws NullPointerException if the specified collection is null
     */
    public @Override boolean retainAll(Collection<?> c) {
        if (!(c instanceof FlagSet<?> es))
            return super.retainAll(c);

        if (es.elementType != elementType) {
            boolean changed = (elements != 0);
            elements = 0;
            return changed;
        }

        long oldElements = elements;
        elements &= es.elements;
        return elements != oldElements;
    }

    /**
     * Removes all of the elements from this set.
     */
    public @Override void clear() {
        elements = 0;
    }

    /**
     * Compares the specified object with this set for equality.  Returns
     * {@code true} if the given object is also a set, the two sets have
     * the same size, and every member of the given set is contained in
     * this set.
     *
     * @param o object to be compared for equality with this set
     * @return {@code true} if the specified object is equal to this set
     */
    public @Override boolean equals(Object o) {
        if (!(o instanceof FlagSet<?> es))
            return super.equals(o);

        if (es.elementType != elementType)
            return elements == 0 && es.elements == 0;
        return es.elements == elements;
    }

    public @Override int hashCode() {
        return (int) (this.elements ^ (this.elements >>> 32));
    }
    
    public int intValue() {
        if (is64bit)
            throw new UnsupportedOperationException("This is a 64-bit flag set");
        return (int)(elements & 0xFFFFFFFF);
    }
    
    public long longValue() {
        return elements;
    }

//    /**
//     * Returns all of the values comprising E.
//     * The result is uncloned, cached, and shared by all callers.
//     */
//    private static <E extends Enum<E>> E[] getUniverse(Class<E> elementType) {
//        return jdk.internal.access.SharedSecrets.getJavaLangAccess()
//                                        .getEnumConstantsShared(elementType);
//    }

    /**
     * Returns all of the values comprising E.
     * The result is uncloned, cached, and shared by all callers.
     */
    private static <E extends Enum<E>> E[] getUniverse(Class<E> elementType) {
        return (E[]) UNIVERSES.computeIfAbsent(elementType, type -> (E[])type.getEnumConstants());
    }
}
