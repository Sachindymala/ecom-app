#!/usr/bin/env python3
"""
Bug Injection Tool for ecom-app
Introduces realistic bugs into the codebase to test code-fixing AI agents.

Usage:
    python scripts/inject_bugs.py inject --count 5 [--difficulty mixed] [--seed 42] [--dry-run]
    python scripts/inject_bugs.py restore
    python scripts/inject_bugs.py verify [--verbose]
    python scripts/inject_bugs.py list [--difficulty easy]
"""

import argparse
import datetime
import json
import os
import random
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

# ==============================================================================
# Bug Template Catalog
# ==============================================================================

SRC = "src/main/java/com/ecom/service"

BUG_TEMPLATES = [
    # ------------------------------------------------------------------
    # CATEGORY: operator_mutation (easy)
    # ------------------------------------------------------------------
    {
        "id": "CART-001",
        "category": "operator_mutation",
        "difficulty": "easy",
        "description": "Changed < to <= in stock check in CartService.addToCart",
        "target_file": f"{SRC}/CartService.java",
        "find_pattern": r"if \(product\.getStockQuantity\(\) < request\.getQuantity\(\)\)",
        "replacement": "if (product.getStockQuantity() <= request.getQuantity())",
        "line_hint": 47,
        "expected_failing_tests": [
            "CartServiceTest#addToCart_NewItem_Success",
            "CartServiceTest#addToCart_ExistingItem_IncrementsQuantity",
        ],
    },
    {
        "id": "CART-002",
        "category": "operator_mutation",
        "difficulty": "easy",
        "description": "Changed < to <= in stock check in CartService.updateCartItem",
        "target_file": f"{SRC}/CartService.java",
        "find_pattern": r"if \(cartItem\.getProduct\(\)\.getStockQuantity\(\) < quantity\)",
        "replacement": "if (cartItem.getProduct().getStockQuantity() <= quantity)",
        "line_hint": 70,
        "expected_failing_tests": [
            "CartServiceTest#updateCartItem_Success",
        ],
    },
    {
        "id": "CART-003",
        "category": "operator_mutation",
        "difficulty": "easy",
        "description": "Changed + to - in quantity increment in CartService.addToCart",
        "target_file": f"{SRC}/CartService.java",
        "find_pattern": r"existing\.setQuantity\(existing\.getQuantity\(\) \+ request\.getQuantity\(\)\)",
        "replacement": "existing.setQuantity(existing.getQuantity() - request.getQuantity())",
        "line_hint": 53,
        "expected_failing_tests": [
            "CartServiceTest#addToCart_ExistingItem_IncrementsQuantity",
        ],
    },
    {
        "id": "ORDER-001",
        "category": "operator_mutation",
        "difficulty": "easy",
        "description": "Changed < to <= in stock check in OrderService.placeOrder",
        "target_file": f"{SRC}/OrderService.java",
        "find_pattern": r"if \(product\.getStockQuantity\(\) < cartItem\.getQuantity\(\)\)",
        "replacement": "if (product.getStockQuantity() <= cartItem.getQuantity())",
        "line_hint": 56,
        "expected_failing_tests": [
            "OrderServiceTest#placeOrder_Success",
            "OrderServiceTest#placeOrder_ReducesStock",
            "OrderServiceTest#placeOrder_MultipleItems_Success",
        ],
    },
    {
        "id": "ORDER-002",
        "category": "operator_mutation",
        "difficulty": "easy",
        "description": "Changed + to - in stock restore in OrderService.cancelOrder",
        "target_file": f"{SRC}/OrderService.java",
        "find_pattern": r"product\.setStockQuantity\(product\.getStockQuantity\(\) \+ item\.getQuantity\(\)\)",
        "replacement": "product.setStockQuantity(product.getStockQuantity() - item.getQuantity())",
        "line_hint": 127,
        "expected_failing_tests": [
            "OrderServiceTest#cancelOrder_RestoresStock",
        ],
    },
    {
        "id": "ORDER-003",
        "category": "operator_mutation",
        "difficulty": "easy",
        "description": "Changed - to + in stock reduction in OrderService.placeOrder",
        "target_file": f"{SRC}/OrderService.java",
        "find_pattern": r"product\.setStockQuantity\(product\.getStockQuantity\(\) - cartItem\.getQuantity\(\)\)",
        "replacement": "product.setStockQuantity(product.getStockQuantity() + cartItem.getQuantity())",
        "line_hint": 75,
        "expected_failing_tests": [
            "OrderServiceTest#placeOrder_ReducesStock",
        ],
    },
    {
        "id": "PRICE-001",
        "category": "operator_mutation",
        "difficulty": "easy",
        "description": "Changed >= to > in shipping threshold check in PricingService",
        "target_file": f"{SRC}/PricingService.java",
        "find_pattern": r"return orderTotal\.compareTo\(FREE_SHIPPING_THRESHOLD\) >= 0",
        "replacement": "return orderTotal.compareTo(FREE_SHIPPING_THRESHOLD) > 0",
        "line_hint": 121,
        "expected_failing_tests": [
            "PricingServiceTest#calculateShippingCost_ExactlyAtThreshold_FreeShipping",
        ],
    },

    # ------------------------------------------------------------------
    # CATEGORY: null_check_removal (medium)
    # ------------------------------------------------------------------
    {
        "id": "USER-001",
        "category": "null_check_removal",
        "difficulty": "medium",
        "description": "Removed username uniqueness check in UserService.registerUser",
        "target_file": f"{SRC}/UserService.java",
        "find_pattern": (
            r"if \(userRepository\.existsByUsername\(request\.getUsername\(\)\)\) \{\s*"
            r"throw new BadRequestException\(\"Username already taken\"\);\s*\}"
        ),
        "replacement": "",
        "line_hint": 25,
        "expected_failing_tests": [
            "UserServiceTest#registerUser_DuplicateUsername_ThrowsBadRequest",
        ],
    },
    {
        "id": "PROD-001",
        "category": "null_check_removal",
        "difficulty": "medium",
        "description": "Removed category null check in ProductService.createProduct",
        "target_file": f"{SRC}/ProductService.java",
        "find_pattern": r"if \(request\.getCategoryId\(\) != null\) \{",
        "replacement": "if (true) {",
        "line_hint": 35,
        "expected_failing_tests": [
            "ProductServiceTest#createProduct_WithoutCategory_Success",
        ],
    },
    {
        "id": "CAT-001",
        "category": "null_check_removal",
        "difficulty": "medium",
        "description": "Removed imageUrl null check in CategoryService.updateCategory",
        "target_file": f"{SRC}/CategoryService.java",
        "find_pattern": r"if \(request\.getImageUrl\(\) != null\) \{",
        "replacement": "if (true) {",
        "line_hint": 47,
        "expected_failing_tests": [
            "CategoryServiceTest#updateCategory_NullImageUrl_DoesNotUpdateImage",
        ],
    },
    {
        "id": "CART-004",
        "category": "null_check_removal",
        "difficulty": "medium",
        "description": "Removed product active check in CartService.addToCart",
        "target_file": f"{SRC}/CartService.java",
        "find_pattern": (
            r"if \(!product\.isActive\(\)\) \{\s*"
            r"throw new BadRequestException\(\"Product is not available\"\);\s*\}"
        ),
        "replacement": "",
        "line_hint": 44,
        "expected_failing_tests": [
            "CartServiceTest#addToCart_InactiveProduct_ThrowsBadRequest",
        ],
    },
    {
        "id": "PRICE-007",
        "category": "null_check_removal",
        "difficulty": "medium",
        "description": "Removed null tax rate default in PricingService.calculateTax",
        "target_file": f"{SRC}/PricingService.java",
        "find_pattern": (
            r"if \(taxRate == null\) \{\s*"
            r"taxRate = DEFAULT_TAX_RATE;\s*\}"
        ),
        "replacement": "",
        "line_hint": 33,
        "expected_failing_tests": [
            "PricingServiceTest#calculateTax_WithNullRate_UsesDefault10Percent",
        ],
    },

    # ------------------------------------------------------------------
    # CATEGORY: exception_swap (medium)
    # ------------------------------------------------------------------
    {
        "id": "USER-003",
        "category": "exception_swap",
        "difficulty": "medium",
        "description": "Changed BadRequestException to RuntimeException for username duplicate",
        "target_file": f"{SRC}/UserService.java",
        "find_pattern": r'throw new BadRequestException\("Username already taken"\)',
        "replacement": 'throw new RuntimeException("Username already taken")',
        "line_hint": 26,
        "expected_failing_tests": [
            "UserServiceTest#registerUser_DuplicateUsername_ThrowsBadRequest",
        ],
    },
    {
        "id": "ORDER-004",
        "category": "exception_swap",
        "difficulty": "medium",
        "description": "Changed BadRequestException to RuntimeException for empty cart",
        "target_file": f"{SRC}/OrderService.java",
        "find_pattern": r'throw new BadRequestException\("Cart is empty"\)',
        "replacement": 'throw new RuntimeException("Cart is empty")',
        "line_hint": 38,
        "expected_failing_tests": [
            "OrderServiceTest#placeOrder_EmptyCart_ThrowsBadRequest",
        ],
    },
    {
        "id": "ORDER-005",
        "category": "exception_swap",
        "difficulty": "medium",
        "description": "Changed BadRequestException to RuntimeException for cancelled order update",
        "target_file": f"{SRC}/OrderService.java",
        "find_pattern": r'throw new BadRequestException\("Cannot update a cancelled order"\)',
        "replacement": 'throw new RuntimeException("Cannot update a cancelled order")',
        "line_hint": 104,
        "expected_failing_tests": [
            "OrderServiceTest#updateOrderStatus_CancelledOrder_ThrowsBadRequest",
        ],
    },
    {
        "id": "PRICE-002",
        "category": "exception_swap",
        "difficulty": "medium",
        "description": "Changed BadRequestException to RuntimeException for tax rate validation",
        "target_file": f"{SRC}/PricingService.java",
        "find_pattern": r'throw new BadRequestException\("Tax rate must be between 0 and 1"\)',
        "replacement": 'throw new RuntimeException("Tax rate must be between 0 and 1")',
        "line_hint": 37,
        "expected_failing_tests": [
            "PricingServiceTest#calculateTax_NegativeTaxRate_ThrowsBadRequest",
            "PricingServiceTest#calculateTax_TaxRateOver100Percent_ThrowsBadRequest",
        ],
    },
    {
        "id": "CAT-003",
        "category": "exception_swap",
        "difficulty": "medium",
        "description": "Changed BadRequestException to RuntimeException for duplicate category",
        "target_file": f"{SRC}/CategoryService.java",
        "find_pattern": r'throw new BadRequestException\("Category already exists: " \+ request\.getName\(\)\)',
        "replacement": 'throw new RuntimeException("Category already exists: " + request.getName())',
        "line_hint": 23,
        "expected_failing_tests": [
            "CategoryServiceTest#createCategory_DuplicateName_ThrowsBadRequest",
        ],
    },

    # ------------------------------------------------------------------
    # CATEGORY: wrong_return (medium)
    # ------------------------------------------------------------------
    {
        "id": "PROD-002",
        "category": "wrong_return",
        "difficulty": "medium",
        "description": "Soft delete sets active=true instead of false in ProductService",
        "target_file": f"{SRC}/ProductService.java",
        "find_pattern": r"product\.setActive\(false\)",
        "replacement": "product.setActive(true)",
        "line_hint": 90,
        "expected_failing_tests": [
            "ProductServiceTest#deleteProduct_SoftDeletesProduct",
        ],
    },
    {
        "id": "ORDER-006",
        "category": "wrong_return",
        "difficulty": "medium",
        "description": "Cancel sets status to CONFIRMED instead of CANCELLED in OrderService",
        "target_file": f"{SRC}/OrderService.java",
        "find_pattern": r"order\.setStatus\(OrderStatus\.CANCELLED\)",
        "replacement": "order.setStatus(OrderStatus.CONFIRMED)",
        "line_hint": 131,
        "expected_failing_tests": [
            "OrderServiceTest#cancelOrder_Success",
        ],
    },
    {
        "id": "USER-004",
        "category": "wrong_return",
        "difficulty": "medium",
        "description": "New user assigned ADMIN role instead of CUSTOMER in UserService",
        "target_file": f"{SRC}/UserService.java",
        "find_pattern": r"\.role\(Role\.CUSTOMER\)",
        "replacement": ".role(Role.ADMIN)",
        "line_hint": 39,
        "expected_failing_tests": [
            "UserServiceTest#registerUser_Success",
        ],
    },
    {
        "id": "ORDER-007",
        "category": "wrong_return",
        "difficulty": "medium",
        "description": "Order created with CONFIRMED instead of PENDING status in OrderService",
        "target_file": f"{SRC}/OrderService.java",
        "find_pattern": r"\.status\(OrderStatus\.PENDING\)",
        "replacement": ".status(OrderStatus.CONFIRMED)",
        "line_hint": 43,
        "expected_failing_tests": [
            "OrderServiceTest#placeOrder_Success",
        ],
    },

    # ------------------------------------------------------------------
    # CATEGORY: removed_line (hard)
    # ------------------------------------------------------------------
    {
        "id": "ORDER-009",
        "category": "removed_line",
        "difficulty": "hard",
        "description": "Commented out cart clearing after order placement in OrderService",
        "target_file": f"{SRC}/OrderService.java",
        "find_pattern": r"cartItemRepository\.deleteByUserId\(userId\);",
        "replacement": "// cartItemRepository.deleteByUserId(userId);",
        "line_hint": 83,
        "expected_failing_tests": [
            "OrderServiceTest#placeOrder_Success",
        ],
    },
    {
        "id": "CAT-002",
        "category": "removed_line",
        "difficulty": "hard",
        "description": "Return unsaved category in CategoryService.createCategory",
        "target_file": f"{SRC}/CategoryService.java",
        "find_pattern": r"return categoryRepository\.save\(category\);",
        "replacement": "return category;",
        "line_hint": 30,
        "expected_failing_tests": [
            "CategoryServiceTest#createCategory_Success",
        ],
    },

    # ------------------------------------------------------------------
    # CATEGORY: string_literal (easy)
    # ------------------------------------------------------------------
    {
        "id": "USER-005",
        "category": "string_literal",
        "difficulty": "easy",
        "description": "Changed error message for duplicate username in UserService",
        "target_file": f"{SRC}/UserService.java",
        "find_pattern": r'"Username already taken"',
        "replacement": '"Username is not available"',
        "line_hint": 26,
        "expected_failing_tests": [
            "UserServiceTest#registerUser_DuplicateUsername_ThrowsBadRequest",
        ],
    },
    {
        "id": "ORDER-011",
        "category": "string_literal",
        "difficulty": "easy",
        "description": "Changed error message for empty cart in OrderService",
        "target_file": f"{SRC}/OrderService.java",
        "find_pattern": r'"Cart is empty"',
        "replacement": '"Shopping cart is empty"',
        "line_hint": 38,
        "expected_failing_tests": [
            "OrderServiceTest#placeOrder_EmptyCart_ThrowsBadRequest",
        ],
    },
    {
        "id": "PRICE-003",
        "category": "string_literal",
        "difficulty": "easy",
        "description": "Changed tax rate validation error message in PricingService",
        "target_file": f"{SRC}/PricingService.java",
        "find_pattern": r'"Tax rate must be between 0 and 1"',
        "replacement": '"Invalid tax rate"',
        "line_hint": 37,
        "expected_failing_tests": [
            "PricingServiceTest#calculateTax_NegativeTaxRate_ThrowsBadRequest",
            "PricingServiceTest#calculateTax_TaxRateOver100Percent_ThrowsBadRequest",
        ],
    },
    {
        "id": "CART-005",
        "category": "string_literal",
        "difficulty": "easy",
        "description": "Changed error message for inactive product in CartService",
        "target_file": f"{SRC}/CartService.java",
        "find_pattern": r'"Product is not available"',
        "replacement": '"Product unavailable"',
        "line_hint": 45,
        "expected_failing_tests": [
            "CartServiceTest#addToCart_InactiveProduct_ThrowsBadRequest",
        ],
    },

    # ------------------------------------------------------------------
    # CATEGORY: rounding_mode (hard)
    # ------------------------------------------------------------------
    {
        "id": "PRICE-004",
        "category": "rounding_mode",
        "difficulty": "hard",
        "description": "Changed HALF_UP to HALF_DOWN in calculateTax rounding",
        "target_file": f"{SRC}/PricingService.java",
        "find_pattern": r"price\.multiply\(taxRate\)\.setScale\(2, RoundingMode\.HALF_UP\)",
        "replacement": "price.multiply(taxRate).setScale(2, RoundingMode.HALF_DOWN)",
        "line_hint": 39,
        "expected_failing_tests": [
            "PricingServiceTest#calculateTax_RoundsHalfUp",
        ],
    },
    {
        "id": "PRICE-005",
        "category": "rounding_mode",
        "difficulty": "hard",
        "description": "Changed HALF_UP to FLOOR in applyPercentageDiscount rounding",
        "target_file": f"{SRC}/PricingService.java",
        "find_pattern": r"return price\.multiply\(discountMultiplier\)\.setScale\(2, RoundingMode\.HALF_UP\)",
        "replacement": "return price.multiply(discountMultiplier).setScale(2, RoundingMode.FLOOR)",
        "line_hint": 74,
        "expected_failing_tests": [
            "PricingServiceTest#applyPercentageDiscount_50Percent",
        ],
    },

    # ------------------------------------------------------------------
    # CATEGORY: logic_inversion (hard)
    # ------------------------------------------------------------------
    {
        "id": "ORDER-012",
        "category": "logic_inversion",
        "difficulty": "hard",
        "description": "Changed || to && in cancel guard for shipped/delivered orders",
        "target_file": f"{SRC}/OrderService.java",
        "find_pattern": (
            r"if \(order\.getStatus\(\) == OrderStatus\.SHIPPED "
            r"\|\| order\.getStatus\(\) == OrderStatus\.DELIVERED\)"
        ),
        "replacement": (
            "if (order.getStatus() == OrderStatus.SHIPPED "
            "&& order.getStatus() == OrderStatus.DELIVERED)"
        ),
        "line_hint": 120,
        "expected_failing_tests": [
            "OrderServiceTest#cancelOrder_ShippedOrder_ThrowsBadRequest",
            "OrderServiceTest#cancelOrder_DeliveredOrder_ThrowsBadRequest",
        ],
    },
    {
        "id": "ORDER-013",
        "category": "logic_inversion",
        "difficulty": "hard",
        "description": "Inverted empty cart check in OrderService.placeOrder",
        "target_file": f"{SRC}/OrderService.java",
        "find_pattern": r"if \(cartItems\.isEmpty\(\)\)",
        "replacement": "if (!cartItems.isEmpty())",
        "line_hint": 37,
        "expected_failing_tests": [
            "OrderServiceTest#placeOrder_Success",
            "OrderServiceTest#placeOrder_ReducesStock",
            "OrderServiceTest#placeOrder_MultipleItems_Success",
        ],
    },
    {
        "id": "USER-007",
        "category": "logic_inversion",
        "difficulty": "hard",
        "description": "Inverted email equality check in UserService.updateUser",
        "target_file": f"{SRC}/UserService.java",
        "find_pattern": (
            r"if \(request\.getEmail\(\) != null && "
            r"!request\.getEmail\(\)\.equals\(user\.getEmail\(\)\)\)"
        ),
        "replacement": (
            "if (request.getEmail() != null && "
            "request.getEmail().equals(user.getEmail()))"
        ),
        "line_hint": 73,
        "expected_failing_tests": [
            "UserServiceTest#updateUser_WithNewEmail_Success",
        ],
    },
    {
        "id": "PRICE-006",
        "category": "logic_inversion",
        "difficulty": "hard",
        "description": "Inverted flat discount floor check in PricingService",
        "target_file": f"{SRC}/PricingService.java",
        "find_pattern": r"return result\.compareTo\(BigDecimal\.ZERO\) < 0",
        "replacement": "return result.compareTo(BigDecimal.ZERO) > 0",
        "line_hint": 86,
        "expected_failing_tests": [
            "PricingServiceTest#applyFlatDiscount_DiscountExceedsPrice_ReturnsZero",
            "PricingServiceTest#applyFlatDiscount_NormalCase",
        ],
    },
]

# ==============================================================================
# Constants
# ==============================================================================

CONFLICT_LINE_DISTANCE = 5
MANIFEST_FILENAME = "scripts/bug_manifest.json"

# ==============================================================================
# Utility Functions
# ==============================================================================


def find_repo_root():
    """Walk up from script directory to find .git directory."""
    current = os.path.dirname(os.path.abspath(__file__))
    while current != os.path.dirname(current):
        if os.path.isdir(os.path.join(current, ".git")):
            return current
        current = os.path.dirname(current)
    print("ERROR: Not inside a git repository.", file=sys.stderr)
    sys.exit(1)


def validate_templates(repo_root):
    """Quick validation that all bug patterns match their target files."""
    errors = []
    for bug in BUG_TEMPLATES:
        filepath = os.path.join(repo_root, bug["target_file"])
        if not os.path.isfile(filepath):
            errors.append(f"{bug['id']}: target file not found: {bug['target_file']}")
            continue
        with open(filepath, "r") as f:
            content = f.read()
        if not re.search(bug["find_pattern"], content, re.MULTILINE | re.DOTALL):
            errors.append(f"{bug['id']}: pattern not found in {bug['target_file']}")
    return errors


# ==============================================================================
# Bug Selection
# ==============================================================================


def select_bugs(count, difficulty, templates):
    """
    Select N non-conflicting bugs.
    Two bugs conflict if they target the same file and their line_hints
    are within CONFLICT_LINE_DISTANCE of each other.
    """
    candidates = [
        b for b in templates
        if difficulty == "mixed" or b["difficulty"] == difficulty
    ]
    random.shuffle(candidates)

    selected = []
    occupied = {}  # file -> list of line_hint values

    for bug in candidates:
        if len(selected) >= count:
            break

        target = bug["target_file"]
        line = bug["line_hint"]

        conflict = False
        if target in occupied:
            for used_line in occupied[target]:
                if abs(line - used_line) < CONFLICT_LINE_DISTANCE:
                    conflict = True
                    break

        if not conflict:
            selected.append(bug)
            occupied.setdefault(target, []).append(line)

    return selected


# ==============================================================================
# Bug Application
# ==============================================================================


def apply_bug(repo_root, bug):
    """Apply a single bug to its target file. Returns metadata about the change."""
    filepath = os.path.join(repo_root, bug["target_file"])
    with open(filepath, "r") as f:
        original = f.read()

    pattern = bug["find_pattern"]
    replacement = bug["replacement"]
    flags = re.MULTILINE | re.DOTALL

    match = re.search(pattern, original, flags)
    if not match:
        raise ValueError(f"Bug {bug['id']}: pattern not found in {bug['target_file']}")

    matched_text = match.group(0)
    line_number = original[: match.start()].count("\n") + 1

    modified = re.sub(pattern, replacement, original, count=1, flags=flags)

    if modified == original:
        raise ValueError(f"Bug {bug['id']}: replacement produced no change")

    with open(filepath, "w") as f:
        f.write(modified)

    return {
        "matched_text": matched_text,
        "line_number": line_number,
    }


# ==============================================================================
# Manifest
# ==============================================================================


def generate_manifest(repo_root, selected_bugs, apply_results, args):
    """Write bug_manifest.json with full details of injected bugs."""
    all_failing = set()
    bug_entries = []

    for bug, result in zip(selected_bugs, apply_results):
        entry = {
            "id": bug["id"],
            "category": bug["category"],
            "difficulty": bug["difficulty"],
            "description": bug["description"],
            "target_file": bug["target_file"],
            "line_number": result["line_number"],
            "original_text": result["matched_text"],
            "replacement_text": bug["replacement"],
            "expected_failing_tests": bug["expected_failing_tests"],
        }
        bug_entries.append(entry)
        all_failing.update(bug["expected_failing_tests"])

    manifest = {
        "injection_timestamp": datetime.datetime.utcnow().isoformat() + "Z",
        "injection_args": {
            "count": args.count,
            "difficulty": args.difficulty,
            "seed": args.seed,
        },
        "bugs_injected": bug_entries,
        "total_bugs": len(selected_bugs),
        "files_modified": sorted(set(b["target_file"] for b in selected_bugs)),
        "expected_test_failures": len(all_failing),
    }

    manifest_path = os.path.join(repo_root, MANIFEST_FILENAME)
    os.makedirs(os.path.dirname(manifest_path), exist_ok=True)
    with open(manifest_path, "w") as f:
        json.dump(manifest, f, indent=2)

    return manifest_path


# ==============================================================================
# JUnit XML Parser
# ==============================================================================


def parse_junit_xml_results(test_results_dir):
    """
    Parse JUnit XML files from Gradle's build/test-results/test/.
    Returns set of 'ClassName#methodName' for failed tests.
    """
    failures = set()
    if not os.path.isdir(test_results_dir):
        return failures

    for filename in os.listdir(test_results_dir):
        if not filename.endswith(".xml"):
            continue
        filepath = os.path.join(test_results_dir, filename)
        try:
            tree = ET.parse(filepath)
            root = tree.getroot()
            for testcase in root.iter("testcase"):
                classname = testcase.get("classname", "")
                name = testcase.get("name", "")
                has_failure = testcase.find("failure") is not None
                has_error = testcase.find("error") is not None
                if has_failure or has_error:
                    simple_class = classname.rsplit(".", 1)[-1] if "." in classname else classname
                    failures.add(f"{simple_class}#{name}")
        except ET.ParseError:
            print(f"  WARNING: Could not parse {filename}", file=sys.stderr)

    return failures


# ==============================================================================
# Commands
# ==============================================================================


def cmd_inject(repo_root, args):
    """Inject N random bugs into the source code."""
    # Safety checks
    result = subprocess.run(
        ["git", "status", "--porcelain", "--", "src/main/java/"],
        capture_output=True, text=True, cwd=repo_root,
    )
    if result.stdout.strip():
        print("ERROR: Source tree has uncommitted changes. Run 'restore' first.",
              file=sys.stderr)
        sys.exit(1)

    manifest_path = os.path.join(repo_root, MANIFEST_FILENAME)
    if os.path.exists(manifest_path):
        print("ERROR: bug_manifest.json already exists. Run 'restore' first.",
              file=sys.stderr)
        sys.exit(1)

    # Validate all templates match current source
    errors = validate_templates(repo_root)
    if errors:
        print("ERROR: Some bug templates have stale patterns:", file=sys.stderr)
        for e in errors:
            print(f"  - {e}", file=sys.stderr)
        sys.exit(1)

    # Set seed
    if args.seed is not None:
        random.seed(args.seed)

    # Select bugs
    selected = select_bugs(args.count, args.difficulty, BUG_TEMPLATES)

    if len(selected) < args.count:
        print(f"WARNING: Only {len(selected)} non-conflicting bugs available "
              f"(requested {args.count})", file=sys.stderr)

    if not selected:
        print("ERROR: No bugs matched the criteria.", file=sys.stderr)
        sys.exit(1)

    # Dry run
    if args.dry_run:
        print(f"Dry run - would inject {len(selected)} bugs:\n")
        for bug in selected:
            print(f"  [{bug['difficulty']:6s}] {bug['id']}: {bug['description']}")
            print(f"           File: {bug['target_file']}  (line ~{bug['line_hint']})")
        return

    # Apply bugs (reverse line order within each file to preserve positions)
    selected_sorted = sorted(selected, key=lambda b: (b["target_file"], -b["line_hint"]))

    apply_results = []
    for bug in selected_sorted:
        try:
            result = apply_bug(repo_root, bug)
            apply_results.append((bug["id"], result))
        except ValueError as e:
            print(f"ERROR: {e}", file=sys.stderr)
            print("Rolling back all changes...", file=sys.stderr)
            subprocess.run(["git", "checkout", "--", "src/main/java/"], cwd=repo_root)
            sys.exit(1)

    # Build result map and reorder to match original selection order
    result_map = {bug_id: res for bug_id, res in apply_results}
    ordered_results = [result_map[bug["id"]] for bug in selected]

    # Generate manifest
    manifest_path = generate_manifest(repo_root, selected, ordered_results, args)

    # Summary
    all_failing = set()
    print(f"\nInjected {len(selected)} bugs:\n")
    for bug in selected:
        print(f"  [{bug['difficulty']:6s}] {bug['id']}: {bug['description']}")
        print(f"           File: {bug['target_file']}  (line ~{bug['line_hint']})")
        all_failing.update(bug["expected_failing_tests"])

    print(f"\nManifest: {manifest_path}")
    print(f"Expected test failures: {len(all_failing)}")
    print(f"\nRun tests:    ./gradlew test")
    print(f"Verify:       python scripts/inject_bugs.py verify")
    print(f"Restore:      python scripts/inject_bugs.py restore")


def cmd_restore(repo_root, _args=None):
    """Restore source files to clean state via git checkout."""
    result = subprocess.run(
        ["git", "checkout", "--", "src/main/java/"],
        capture_output=True, text=True, cwd=repo_root,
    )
    if result.returncode != 0:
        print(f"ERROR: git checkout failed: {result.stderr}", file=sys.stderr)
        sys.exit(1)

    manifest_path = os.path.join(repo_root, MANIFEST_FILENAME)
    if os.path.exists(manifest_path):
        os.remove(manifest_path)
        print("Removed bug_manifest.json")

    print("Source files restored to clean state.")


def cmd_verify(repo_root, args):
    """Run tests and cross-reference results with the bug manifest."""
    manifest_path = os.path.join(repo_root, MANIFEST_FILENAME)
    if not os.path.exists(manifest_path):
        print("ERROR: No bug_manifest.json found. Run 'inject' first.",
              file=sys.stderr)
        sys.exit(1)

    with open(manifest_path) as f:
        manifest = json.load(f)

    # Run tests
    print("Running tests...\n")
    gradle_cmd = ["./gradlew", "test", "--no-daemon"]
    try:
        subprocess.run(gradle_cmd, capture_output=True, text=True,
                       cwd=repo_root, timeout=300)
    except subprocess.TimeoutExpired:
        print("ERROR: Test execution timed out (5 min limit).", file=sys.stderr)
        sys.exit(1)

    # Parse results
    test_results_dir = os.path.join(repo_root, "build", "test-results", "test")
    actual_failures = parse_junit_xml_results(test_results_dir)

    # Cross-reference
    expected_failures = set()
    for bug in manifest["bugs_injected"]:
        for test in bug["expected_failing_tests"]:
            expected_failures.add(test)

    correctly_caught = expected_failures & actual_failures
    missed = expected_failures - actual_failures
    unexpected = actual_failures - expected_failures

    # Report
    print("=" * 60)
    print("  BUG INJECTION VERIFICATION REPORT")
    print("=" * 60)
    print(f"  Bugs injected:          {manifest['total_bugs']}")
    print(f"  Expected failing tests: {len(expected_failures)}")
    print(f"  Actual failing tests:   {len(actual_failures)}")
    print(f"  Correctly caught:       {len(correctly_caught)}")
    print(f"  Missed (not caught):    {len(missed)}")
    print(f"  Unexpected failures:    {len(unexpected)}")
    print("=" * 60)

    if missed:
        print("\n  MISSED - Expected to fail but passed:")
        for t in sorted(missed):
            print(f"    - {t}")

    if unexpected:
        print("\n  UNEXPECTED - Failed but not expected (cascade effects):")
        for t in sorted(unexpected):
            print(f"    - {t}")

    # Per-bug breakdown
    print(f"\n  Per-bug breakdown:\n")
    for bug in manifest["bugs_injected"]:
        bug_tests = set(bug["expected_failing_tests"])
        caught = bug_tests & actual_failures
        status = "DETECTED" if caught else "MISSED"
        icon = "X" if caught else " "
        print(f"  [{icon}] {bug['id']:12s} [{bug['difficulty']:6s}] {bug['description']}")
        if args.verbose:
            for t in bug["expected_failing_tests"]:
                indicator = "FAIL" if t in actual_failures else "PASS"
                print(f"       [{indicator}] {t}")

    # Summary
    detected = sum(
        1 for bug in manifest["bugs_injected"]
        if set(bug["expected_failing_tests"]) & actual_failures
    )
    total = manifest["total_bugs"]
    print(f"\n  Result: {detected}/{total} bugs detected by tests")
    print("=" * 60)

    sys.exit(0 if not missed else 1)


def cmd_list(repo_root, args):
    """List all available bug templates."""
    difficulty = getattr(args, "difficulty", None)
    bugs = BUG_TEMPLATES
    if difficulty:
        bugs = [b for b in bugs if b["difficulty"] == difficulty]

    # Group by category
    categories = {}
    for bug in bugs:
        categories.setdefault(bug["category"], []).append(bug)

    print(f"Available bugs: {len(bugs)} total\n")
    for cat, cat_bugs in sorted(categories.items()):
        print(f"  {cat} ({len(cat_bugs)}):")
        for bug in cat_bugs:
            print(f"    [{bug['difficulty']:6s}] {bug['id']:12s} {bug['description']}")
        print()

    # Stats
    easy = sum(1 for b in bugs if b["difficulty"] == "easy")
    medium = sum(1 for b in bugs if b["difficulty"] == "medium")
    hard = sum(1 for b in bugs if b["difficulty"] == "hard")
    print(f"  Easy: {easy}  |  Medium: {medium}  |  Hard: {hard}")


# ==============================================================================
# CLI Entry Point
# ==============================================================================


def main():
    parser = argparse.ArgumentParser(
        description="Bug injection tool for ecom-app AI agent testing",
    )
    subparsers = parser.add_subparsers(dest="command", required=True)

    # inject
    inject_p = subparsers.add_parser("inject", help="Inject bugs into source code")
    inject_p.add_argument("--count", "-n", type=int, required=True,
                          help="Number of bugs to inject")
    inject_p.add_argument("--difficulty", "-d",
                          choices=["easy", "medium", "hard", "mixed"],
                          default="mixed",
                          help="Difficulty filter (default: mixed)")
    inject_p.add_argument("--seed", type=int, default=None,
                          help="Random seed for reproducibility")
    inject_p.add_argument("--dry-run", action="store_true",
                          help="Show what would be injected without modifying files")

    # restore
    subparsers.add_parser("restore", help="Restore source files to clean state")

    # verify
    verify_p = subparsers.add_parser("verify", help="Run tests and verify against manifest")
    verify_p.add_argument("--verbose", "-v", action="store_true",
                          help="Show per-test details")

    # list
    list_p = subparsers.add_parser("list", help="List available bug templates")
    list_p.add_argument("--difficulty", "-d",
                        choices=["easy", "medium", "hard"],
                        default=None,
                        help="Filter by difficulty")

    args = parser.parse_args()
    repo_root = find_repo_root()

    if args.command == "inject":
        cmd_inject(repo_root, args)
    elif args.command == "restore":
        cmd_restore(repo_root, args)
    elif args.command == "verify":
        cmd_verify(repo_root, args)
    elif args.command == "list":
        cmd_list(repo_root, args)


if __name__ == "__main__":
    main()