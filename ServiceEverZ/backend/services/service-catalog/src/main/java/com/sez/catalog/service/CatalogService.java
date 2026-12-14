package com.sez.catalog.service;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sez.catalog.dto.CatalogDtos;
import com.sez.catalog.entity.Category;
import com.sez.catalog.entity.ServiceRequest;
import com.sez.catalog.entity.ServiceType;
import com.sez.catalog.entity.Subcategory;
import com.sez.catalog.exception.DeleteNotAllowedException;
import com.sez.catalog.repository.CategoryRepository;
import com.sez.catalog.repository.ServiceItemRepository;
import com.sez.catalog.repository.ServiceRequestRepository;
import com.sez.catalog.repository.ServiceTypeRepository;
import com.sez.catalog.repository.SubcategoryRepository;

@Service
public class CatalogService {

    private final ServiceTypeRepository typeRepo;
    private final CategoryRepository catRepo;
    private final SubcategoryRepository subRepo;
    private final ServiceItemRepository itemRepo;
    private final ServiceRequestRepository reqRepo;

    public CatalogService(ServiceTypeRepository typeRepo,
                          CategoryRepository catRepo,
                          SubcategoryRepository subRepo,
                          ServiceItemRepository itemRepo,
                          ServiceRequestRepository reqRepo) {
        this.typeRepo = typeRepo;
        this.catRepo = catRepo;
        this.subRepo = subRepo;
        this.itemRepo = itemRepo;
        this.reqRepo = reqRepo;
    }

    // ── Service Types ──────────────────────────────────────────────
    public List<CatalogDtos.ServiceTypeResponse> getAllTypes() {
        return getAllTypes(false);
    }

    public List<CatalogDtos.ServiceTypeResponse> getAllTypes(boolean activeOnly) {
        List<ServiceType> types = activeOnly ? typeRepo.findByActiveTrue() : typeRepo.findAll();
        return types.stream().map(this::toTypeResponse).collect(Collectors.toList());
    }

    /** Names must contain at least one letter (rejects numbers-only / symbols-only values). */
    private String validName(String name, boolean isServiceType) {
        String v = name == null ? "" : name.trim();
        if (v.isEmpty()) {
            throw new IllegalArgumentException("Name is required");
        }
        if (v.codePoints().noneMatch(Character::isLetter)) {
            throw new IllegalArgumentException(isServiceType
                ? "Service Type must contain alphabetic characters and cannot consist only of numbers or special characters."
                : "The value must contain valid alphabetic characters and cannot consist only of numbers or special characters.");
        }
        return v;
    }

    public CatalogDtos.ServiceTypeResponse createType(CatalogDtos.ServiceTypeRequest req) {
        ServiceType t = new ServiceType();
        t.setName(validName(req.getName(), true));
        t.setActive(true);
        return toTypeResponse(typeRepo.save(t));
    }

    public CatalogDtos.ServiceTypeResponse updateType(Long id, CatalogDtos.ServiceTypeRequest req) {
        ServiceType t = typeRepo.findById(id).orElseThrow(() -> new RuntimeException("Not found"));
        t.setName(validName(req.getName(), true));
        return toTypeResponse(typeRepo.save(t));
    }

    /**
     * Toggle active/inactive status of a Service Type.
     * Only ITSM Manager should call this (enforced at gateway/controller level).
     */
    @Transactional
    public CatalogDtos.ServiceTypeResponse toggleTypeActive(Long id) {
        ServiceType t = typeRepo.findById(id).orElseThrow(() -> new RuntimeException("Not found"));
        t.setActive(!t.isActive());
        return toTypeResponse(typeRepo.save(t));
    }

    @Transactional
    public void deleteType(Long id) {
        if (catRepo.existsByServiceType_Id(id)) {
            throw new DeleteNotAllowedException(
                "Cannot delete Service Type. Delete all categories, subcategories and services under it first."
            );
        }
        typeRepo.deleteById(id);
    }

    // ── Categories ──────────────────────────────────────────────
    public List<CatalogDtos.CategoryResponse> getAllCategories() {
        return getAllCategories(false);
    }

    public List<CatalogDtos.CategoryResponse> getAllCategories(boolean activeOnly) {
        List<Category> cats = activeOnly ? catRepo.findByActiveTrue() : catRepo.findAll();
        return cats.stream().map(this::toCatResponse).collect(Collectors.toList());
    }

    public List<CatalogDtos.CategoryResponse> getCategoriesByType(Long typeId) {
        return getCategoriesByType(typeId, false);
    }

    public List<CatalogDtos.CategoryResponse> getCategoriesByType(Long typeId, boolean activeOnly) {
        List<Category> cats = activeOnly
                ? catRepo.findByServiceType_IdAndActiveTrue(typeId)
                : catRepo.findByServiceType_Id(typeId);
        return cats.stream().map(this::toCatResponse).collect(Collectors.toList());
    }

    public CatalogDtos.CategoryResponse createCategory(CatalogDtos.CategoryRequest req) {
        ServiceType type = typeRepo.findById(req.getServiceTypeId())
                .orElseThrow(() -> new RuntimeException("Service type not found"));
        Category c = new Category();
        c.setName(validName(req.getName(), false));
        c.setServiceType(type);
        c.setActive(true);
        return toCatResponse(catRepo.save(c));
    }

    public CatalogDtos.CategoryResponse updateCategory(Long id, CatalogDtos.CategoryRequest req) {
        Category c = catRepo.findById(id).orElseThrow(() -> new RuntimeException("Not found"));
        c.setName(validName(req.getName(), false));
        if (req.getServiceTypeId() != null) {
            ServiceType type = typeRepo.findById(req.getServiceTypeId())
                    .orElseThrow(() -> new RuntimeException("Service type not found"));
            c.setServiceType(type);
        }
        return toCatResponse(catRepo.save(c));
    }

    /**
     * Toggle active/inactive status of a Category.
     * Only ITSM Manager should call this (enforced at gateway/controller level).
     */
    @Transactional
    public CatalogDtos.CategoryResponse toggleCategoryActive(Long id) {
        Category c = catRepo.findById(id).orElseThrow(() -> new RuntimeException("Not found"));
        c.setActive(!c.isActive());
        return toCatResponse(catRepo.save(c));
    }

    public void deleteCategory(Long id) {
        catRepo.deleteById(id);
    }

    // ── Subcategories ──────────────────────────────────────────────
    public List<CatalogDtos.SubcategoryResponse> getSubcategoriesByCategory(Long catId) {
        return getSubcategoriesByCategory(catId, false);
    }

    public List<CatalogDtos.SubcategoryResponse> getSubcategoriesByCategory(Long catId, boolean activeOnly) {
        List<Subcategory> subs = activeOnly
                ? subRepo.findByCategory_IdAndActiveTrue(catId)
                : subRepo.findByCategory_Id(catId);
        return subs.stream().map(this::toSubResponse).collect(Collectors.toList());
    }

    public CatalogDtos.SubcategoryResponse createSubcategory(CatalogDtos.SubcategoryRequest req) {
        Category cat = catRepo.findById(req.getCategoryId())
                .orElseThrow(() -> new RuntimeException("Category not found"));
        Subcategory s = new Subcategory();
        s.setName(validName(req.getName(), false));
        s.setCategory(cat);
        s.setActive(true);
        return toSubResponse(subRepo.save(s));
    }

    public CatalogDtos.SubcategoryResponse updateSubcategory(Long id, CatalogDtos.SubcategoryRequest req) {
        Subcategory s = subRepo.findById(id).orElseThrow(() -> new RuntimeException("Not found"));
        s.setName(validName(req.getName(), false));
        if (req.getCategoryId() != null) {
            Category cat = catRepo.findById(req.getCategoryId())
                    .orElseThrow(() -> new RuntimeException("Category not found"));
            s.setCategory(cat);
        }
        return toSubResponse(subRepo.save(s));
    }

    /**
     * Toggle active/inactive status of a Subcategory.
     * Only ITSM Manager should call this (enforced at gateway/controller level).
     */
    @Transactional
    public CatalogDtos.SubcategoryResponse toggleSubcategoryActive(Long id) {
        Subcategory s = subRepo.findById(id).orElseThrow(() -> new RuntimeException("Not found"));
        s.setActive(!s.isActive());
        return toSubResponse(subRepo.save(s));
    }

    public void deleteSubcategory(Long id) {
        subRepo.deleteById(id);
    }

    // ── Services/Items ──────────────────────────────────────────────

    /**
     * Manager view: returns ALL services regardless of active status.
     * End-user view: pass activeOnly=true to get only active services.
     */
    public List<CatalogDtos.ServiceItemResponse> getAllServices(boolean activeOnly) {
        if (activeOnly) {
            return itemRepo.findByActiveTrue().stream().map(this::toItemResponse).collect(Collectors.toList());
        }
        return itemRepo.findAll().stream().map(this::toItemResponse).collect(Collectors.toList());
    }

    public List<CatalogDtos.ServiceItemResponse> getServicesBySubcategory(Long subId, boolean activeOnly) {
        if (activeOnly) {
            return itemRepo.findBySubcategory_IdAndActiveTrue(subId).stream().map(this::toItemResponse).collect(Collectors.toList());
        }
        return itemRepo.findBySubcategory_Id(subId).stream().map(this::toItemResponse).collect(Collectors.toList());
    }

    public List<CatalogDtos.ServiceItemResponse> getServicesByCategory(Long catId, boolean activeOnly) {
        if (activeOnly) {
            return itemRepo.findByCategory_IdAndActiveTrue(catId).stream().map(this::toItemResponse).collect(Collectors.toList());
        }
        return itemRepo.findByCategory_Id(catId).stream().map(this::toItemResponse).collect(Collectors.toList());
    }

    /** Single lookups used by ticket-service to resolve names / parent ids from an id. */
    public CatalogDtos.CategoryResponse getCategoryById(Long id) {
        return toCatResponse(catRepo.findById(id).orElseThrow(() -> new RuntimeException("Category not found")));
    }

    public CatalogDtos.SubcategoryResponse getSubcategoryById(Long id) {
        return toSubResponse(subRepo.findById(id).orElseThrow(() -> new RuntimeException("Subcategory not found")));
    }

    public CatalogDtos.ServiceItemResponse getServiceById(Long id) {
        return toItemResponse(itemRepo.findById(id).orElseThrow(() -> new RuntimeException("Service not found")));
    }

    public CatalogDtos.ServiceItemResponse createService(CatalogDtos.ServiceItemRequest req) {
        Category cat = catRepo.findById(req.getCategoryId())
                .orElseThrow(() -> new RuntimeException("Category not found"));
        Subcategory sub = subRepo.findById(req.getSubcategoryId())
                .orElseThrow(() -> new RuntimeException("Subcategory not found"));
        if (req.getSlaHours() != null && req.getSlaHours() < 0) {
            throw new IllegalArgumentException("SLA (hours) must be a positive number");
        }

        com.sez.catalog.entity.Service s = new com.sez.catalog.entity.Service();
        s.setName(validName(req.getName(), false));
        s.setDescription(req.getDescription());
        s.setCategory(cat);
        s.setSubcategory(sub);
        s.setSlaHours(req.getSlaHours());
        s.setRequiresApproval(req.isRequiresApproval());
        s.setApprovalRole(req.getApprovalRole());
        s.setAccessDateRequired(req.isAccessDateRequired());
        s.setActive(true); // new items are active by default
        return toItemResponse(itemRepo.save(s));
    }

    public CatalogDtos.ServiceItemResponse updateService(Long id, CatalogDtos.ServiceItemRequest req) {
        com.sez.catalog.entity.Service s = itemRepo.findById(id)
                .orElseThrow(() -> new RuntimeException("Service not found"));
        if (req.getSlaHours() != null && req.getSlaHours() < 0) {
            throw new IllegalArgumentException("SLA (hours) must be a positive number");
        }
        s.setName(validName(req.getName(), false));
        s.setDescription(req.getDescription());
        s.setSlaHours(req.getSlaHours());
        s.setRequiresApproval(req.isRequiresApproval());
        s.setApprovalRole(req.getApprovalRole());
        s.setAccessDateRequired(req.isAccessDateRequired());

        if (req.getCategoryId() != null) {
            Category cat = catRepo.findById(req.getCategoryId())
                    .orElseThrow(() -> new RuntimeException("Category not found"));
            s.setCategory(cat);
        }
        if (req.getSubcategoryId() != null) {
            Subcategory sub = subRepo.findById(req.getSubcategoryId())
                    .orElseThrow(() -> new RuntimeException("Subcategory not found"));
            s.setSubcategory(sub);
        }
        return toItemResponse(itemRepo.save(s));
    }

    /**
     * Toggle active/inactive status of a catalog item.
     * Only ITSM Manager should call this (enforced at gateway/controller level).
     */
    @Transactional
    public CatalogDtos.ServiceItemResponse toggleServiceActive(Long id) {
        com.sez.catalog.entity.Service s = itemRepo.findById(id)
                .orElseThrow(() -> new RuntimeException("Service not found"));
        s.setActive(!s.isActive());
        return toItemResponse(itemRepo.save(s));
    }

    public void deleteService(Long id) {
        itemRepo.deleteById(id);
    }

    // ── Requests ──────────────────────────────────────────────
    public CatalogDtos.ServiceRequestResponse submitRequest(CatalogDtos.SubmitRequestBody body) {
        com.sez.catalog.entity.Service svc = itemRepo.findById(body.getServiceId())
                .orElseThrow(() -> new RuntimeException("Service not found"));

        if (!svc.isActive()) {
            throw new RuntimeException("Cannot submit a request for an inactive service.");
        }

        ServiceRequest req = new ServiceRequest();
        req.setService(svc);
        req.setRequestedBy(body.getRequestedBy() != null ? body.getRequestedBy() : 1L);
        req.setNotes(body.getNotes());
        req.setStatus(body.getStatus() != null ? body.getStatus() : "SUBMITTED");
        return toReqResponse(reqRepo.save(req));
    }

    public List<CatalogDtos.ServiceRequestResponse> getAllRequests() {
        return reqRepo.findAll().stream().map(this::toReqResponse).collect(Collectors.toList());
    }

    public CatalogDtos.ServiceRequestResponse getRequestById(Long id) {
        return toReqResponse(reqRepo.findById(id).orElseThrow(() -> new RuntimeException("Request not found")));
    }

    @Transactional
    public CatalogDtos.ServiceRequestResponse patchRequest(Long id, CatalogDtos.PatchRequestBody body) {
        ServiceRequest req = reqRepo.findById(id).orElseThrow(() -> new RuntimeException("Request not found"));
        if (body.getStatus() != null) req.setStatus(body.getStatus());
        if (body.getCancellationReason() != null) req.setCancellationReason(body.getCancellationReason());
        return toReqResponse(reqRepo.save(req));
    }

    // ── Manager: Catalog Tree ──────────────────────────────────────────────
    public List<CatalogDtos.CatalogTreeNode> getCatalogTree() {
        return typeRepo.findAll().stream().map(type -> {
            CatalogDtos.CatalogTreeNode node = new CatalogDtos.CatalogTreeNode();
            node.setId(type.getId());
            node.setName(type.getName());
            node.setActive(type.isActive());

            List<CatalogDtos.CategoryTreeNode> catNodes = catRepo.findByServiceType_Id(type.getId()).stream().map(cat -> {
                CatalogDtos.CategoryTreeNode catNode = new CatalogDtos.CategoryTreeNode();
                catNode.setId(cat.getId());
                catNode.setName(cat.getName());
                catNode.setActive(cat.isActive());

                List<CatalogDtos.SubcategoryTreeNode> subNodes = subRepo.findByCategory_Id(cat.getId()).stream().map(sub -> {
                    CatalogDtos.SubcategoryTreeNode subNode = new CatalogDtos.SubcategoryTreeNode();
                    subNode.setId(sub.getId());
                    subNode.setName(sub.getName());
                    subNode.setActive(sub.isActive());
                    // Manager tree shows ALL items including inactive
                    subNode.setItems(itemRepo.findBySubcategory_Id(sub.getId()).stream()
                            .map(this::toItemResponse).collect(Collectors.toList()));
                    return subNode;
                }).collect(Collectors.toList());

                catNode.setSubcategories(subNodes);
                return catNode;
            }).collect(Collectors.toList());

            node.setCategories(catNodes);
            return node;
        }).collect(Collectors.toList());
    }

    // ── Mappers ──────────────────────────────────────────────
    private CatalogDtos.ServiceTypeResponse toTypeResponse(ServiceType t) {
        CatalogDtos.ServiceTypeResponse r = new CatalogDtos.ServiceTypeResponse();
        r.setId(t.getId());
        r.setName(t.getName());
        r.setActive(t.isActive());
        return r;
    }

    private CatalogDtos.CategoryResponse toCatResponse(Category c) {
        CatalogDtos.CategoryResponse r = new CatalogDtos.CategoryResponse();
        r.setId(c.getId());
        r.setName(c.getName());
        r.setServiceTypeId(c.getServiceTypeId());
        r.setActive(c.isActive());
        return r;
    }

    private CatalogDtos.SubcategoryResponse toSubResponse(Subcategory s) {
        CatalogDtos.SubcategoryResponse r = new CatalogDtos.SubcategoryResponse();
        r.setId(s.getId());
        r.setName(s.getName());
        r.setCategoryId(s.getCategoryId());
        r.setActive(s.isActive());
        return r;
    }

    private CatalogDtos.ServiceItemResponse toItemResponse(com.sez.catalog.entity.Service s) {
        CatalogDtos.ServiceItemResponse r = new CatalogDtos.ServiceItemResponse();
        r.setId(s.getId());
        r.setName(s.getName());
        r.setDescription(s.getDescription());
        r.setCategoryId(s.getCategoryId());
        r.setSubcategoryId(s.getSubcategoryId());
        r.setSlaHours(s.getSlaHours());
        r.setRequiresApproval(s.isRequiresApproval());
        r.setApprovalRole(s.getApprovalRole());
        r.setAccessDateRequired(s.isAccessDateRequired());
        r.setActive(s.isActive());
        return r;
    }

    private CatalogDtos.ServiceRequestResponse toReqResponse(ServiceRequest req) {
        CatalogDtos.ServiceRequestResponse r = new CatalogDtos.ServiceRequestResponse();
        r.setId(req.getId());
        r.setServiceId(req.getService().getId());
        r.setServiceName(req.getService().getName());
        r.setRequestedBy(req.getRequestedBy());
        r.setStatus(req.getStatus());
        r.setNotes(req.getNotes());
        r.setCancellationReason(req.getCancellationReason());
        r.setCreatedAt(req.getCreatedAt());
        r.setUpdatedAt(req.getUpdatedAt());
        return r;
    }
}
