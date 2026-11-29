package in.medmate.pharmacy_server.cart;

import in.medmate.pharmacy_server.customer.DeliveryChargePolicy;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Enumerates minimal pharmacy stacks: groups of pharmacies whose combined stock covers every
 * cart line. Stacks are ranked with the fewest pharmacies first, then lowest estimated payable,
 * then pharmacy ids, and capped at {@link #MAX_STACKS}.
 */
public final class StackRules {

    public static final int MAX_STACKS = 5;
    public static final int MAX_PHARMACIES = 4;
    public static final int MAX_POOL = 30;

    private StackRules() {}

    public record Stack(
            List<UUID> pharmacyIds, Map<String, UUID> assignment, BigDecimal merchandise, BigDecimal estimatedTotal) {}

    public record Selection(List<Stack> stacks, List<String> unfulfillableItems) {}

    /**
     * Enumerates up to {@link #MAX_STACKS} minimal stacks that cover every line, ordered per the
     * ranking rules, plus the list of lines no pharmacy in the pool can cover. When any line is
     * unfulfillable there are no stacks at all.
     */
    public static Selection select(List<CartRules.Line> lines, List<CartRules.Offer> offers) {
        List<CartRules.Line> ordered = dedup(lines);
        if (ordered.isEmpty()) {
            return new Selection(List.of(), List.of());
        }
        Map<String, Integer> index = new LinkedHashMap<>();
        for (CartRules.Line line : ordered) {
            index.putIfAbsent(line.productId(), index.size());
        }
        Map<UUID, Map<String, CartRules.Offer>> stock = new LinkedHashMap<>();
        Map<UUID, Double> distances = new LinkedHashMap<>();
        for (CartRules.Offer offer : offers) {
            if (!index.containsKey(offer.productId())) {
                continue;
            }
            stock.computeIfAbsent(offer.pharmacyId(), key -> new LinkedHashMap<>())
                    .put(offer.productId(), offer);
            distances.putIfAbsent(offer.pharmacyId(), offer.distanceKm());
        }
        Set<UUID> pool = pool(stock, distances);
        Map<UUID, BitSet> masks = masks(ordered, index, stock, pool);
        List<String> unfulfillable = unfulfillable(ordered, stock, pool);
        if (!unfulfillable.isEmpty()) {
            return new Selection(List.of(), unfulfillable);
        }
        if (masks.isEmpty()) {
            return new Selection(List.of(), List.of());
        }
        BitSet covered = new BitSet(index.size());
        covered.set(0, index.size());
        List<LinkedHashSet<UUID>> found = new ArrayList<>();
        int limit = Math.min(MAX_PHARMACIES, masks.size());
        for (int size = 1; size <= limit; size++) {
            enumerate(new ArrayList<>(masks.keySet()), masks, covered, new LinkedHashSet<>(), 0, size, found);
            if (found.size() >= MAX_STACKS) {
                break;
            }
        }
        List<Stack> stacks = new ArrayList<>();
        for (LinkedHashSet<UUID> ids : found) {
            stacks.add(stack(ids, ordered, stock, distances));
        }
        stacks.sort(Comparator.comparingInt((Stack stack) -> stack.pharmacyIds().size())
                .thenComparing(Stack::estimatedTotal)
                .thenComparing(stack -> ids(stack.pharmacyIds())));
        if (stacks.size() > MAX_STACKS) {
            stacks = stacks.subList(0, MAX_STACKS);
        }
        return new Selection(stacks, List.of());
    }

    private static void enumerate(
            List<UUID> pharmacies,
            Map<UUID, BitSet> masks,
            BitSet covered,
            LinkedHashSet<UUID> picked,
            int start,
            int size,
            List<LinkedHashSet<UUID>> found) {
        if (picked.size() == size) {
            if (covers(masks, picked, covered) && minimal(masks, picked, covered)) {
                found.add(new LinkedHashSet<>(picked));
            }
            return;
        }
        for (int position = start; position < pharmacies.size(); position++) {
            UUID pharmacy = pharmacies.get(position);
            picked.add(pharmacy);
            enumerate(pharmacies, masks, covered, picked, position + 1, size, found);
            picked.remove(pharmacy);
        }
    }

    private static boolean covers(Map<UUID, BitSet> masks, Set<UUID> picked, BitSet covered) {
        BitSet union = new BitSet();
        for (UUID pharmacy : picked) {
            union.or(masks.get(pharmacy));
        }
        return union.equals(covered);
    }

    private static boolean minimal(Map<UUID, BitSet> masks, Set<UUID> picked, BitSet covered) {
        for (UUID pharmacy : picked) {
            BitSet without = new BitSet();
            for (UUID other : picked) {
                if (!other.equals(pharmacy)) {
                    without.or(masks.get(other));
                }
            }
            if (without.equals(covered)) {
                return false;
            }
        }
        return true;
    }

    private static Stack stack(
            Set<UUID> picked,
            List<CartRules.Line> ordered,
            Map<UUID, Map<String, CartRules.Offer>> stock,
            Map<UUID, Double> distances) {
        Map<String, UUID> assignment = new LinkedHashMap<>();
        BigDecimal merchandise = BigDecimal.ZERO;
        for (CartRules.Line line : ordered) {
            CartRules.Offer best = null;
            for (UUID pharmacy : picked) {
                CartRules.Offer offer = stock.get(pharmacy).get(line.productId());
                if (offer == null || offer.availableQty() < line.qty()) {
                    continue;
                }
                if (best == null
                        || offer.onlinePrice().compareTo(best.onlinePrice()) < 0
                        || (offer.onlinePrice().compareTo(best.onlinePrice()) == 0 && prefer(offer, best))) {
                    best = offer;
                }
            }
            if (best != null) {
                assignment.put(line.productId(), best.pharmacyId());
                merchandise = merchandise.add(best.onlinePrice().multiply(BigDecimal.valueOf(line.qty())));
            }
        }
        BigDecimal delivery = BigDecimal.ZERO;
        for (UUID pharmacy : picked) {
            delivery = delivery.add(DeliveryChargePolicy.quote(distances.getOrDefault(pharmacy, 0.0))
                    .amount());
        }
        return new Stack(
                List.copyOf(picked),
                assignment,
                merchandise.setScale(2, RoundingMode.HALF_UP),
                merchandise.add(delivery).setScale(2, RoundingMode.HALF_UP));
    }

    private static List<CartRules.Line> dedup(List<CartRules.Line> lines) {
        Map<String, CartRules.Line> unique = new LinkedHashMap<>();
        for (CartRules.Line line : lines) {
            unique.putIfAbsent(line.productId(), line);
        }
        return new ArrayList<>(unique.values());
    }

    private static Set<UUID> pool(Map<UUID, Map<String, CartRules.Offer>> stock, Map<UUID, Double> distances) {
        List<UUID> ranked = new ArrayList<>(stock.keySet());
        ranked.sort(Comparator.comparing((UUID id) -> distances.getOrDefault(id, Double.MAX_VALUE))
                .thenComparing(id -> id));
        if (ranked.size() > MAX_POOL) {
            ranked = new ArrayList<>(ranked.subList(0, MAX_POOL));
        }
        return new LinkedHashSet<>(ranked);
    }

    private static Map<UUID, BitSet> masks(
            List<CartRules.Line> ordered,
            Map<String, Integer> index,
            Map<UUID, Map<String, CartRules.Offer>> stock,
            Set<UUID> pool) {
        Map<UUID, BitSet> masks = new LinkedHashMap<>();
        for (UUID pharmacy : pool) {
            Map<String, CartRules.Offer> shelf = stock.get(pharmacy);
            BitSet mask = new BitSet(index.size());
            for (CartRules.Line line : ordered) {
                CartRules.Offer offer = shelf.get(line.productId());
                if (offer != null && offer.availableQty() >= line.qty()) {
                    mask.set(index.get(line.productId()));
                }
            }
            if (!mask.isEmpty()) {
                masks.put(pharmacy, mask);
            }
        }
        return masks;
    }

    private static List<String> unfulfillable(
            List<CartRules.Line> ordered, Map<UUID, Map<String, CartRules.Offer>> stock, Set<UUID> pool) {
        List<String> missing = new ArrayList<>();
        for (CartRules.Line line : ordered) {
            boolean covered = false;
            for (UUID pharmacy : pool) {
                CartRules.Offer offer = stock.get(pharmacy).get(line.productId());
                if (offer != null && offer.availableQty() >= line.qty()) {
                    covered = true;
                    break;
                }
            }
            if (!covered) {
                missing.add(line.productId());
            }
        }
        return missing;
    }

    private static String ids(List<UUID> pharmacyIds) {
        StringBuilder text = new StringBuilder();
        for (UUID pharmacy : pharmacyIds) {
            text.append(pharmacy.toString());
        }
        return text.toString();
    }

    private static boolean prefer(CartRules.Offer candidate, CartRules.Offer current) {
        int distance = Double.compare(candidate.distanceKm(), current.distanceKm());
        if (distance != 0) {
            return distance < 0;
        }
        return candidate.pharmacyId().compareTo(current.pharmacyId()) < 0;
    }
}
