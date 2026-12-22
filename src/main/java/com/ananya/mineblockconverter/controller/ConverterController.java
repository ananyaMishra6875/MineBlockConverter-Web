package com.ananya.mineblockconverter.controller;

import com.ananya.mineblockconverter.service.ConverterService;
import org.springframework.web.bind.annotation.*;

import com.ananya.mineblockconverter.model.BatchResult;
import com.ananya.mineblockconverter.model.ConversionResult;
import com.ananya.mineblockconverter.model.MaterialGroup;
import com.ananya.mineblockconverter.model.WoodType;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;
import java.util.Map;

@RestController
public class ConverterController {

    private final ConverterService converterService;

    public ConverterController(ConverterService converterService) {
        this.converterService = converterService;
    }

    @GetMapping("/hello")
    public String hello() {
        return "MineBlockConverter is running!";
    }

    @GetMapping("/materials")
    public List<String> getMaterials() {
        return converterService.getMaterialNames();
    }

    @GetMapping("/materials/groups")
    public List<MaterialGroup> getMaterialGroups() {
        return converterService.getMaterialGroups();
    }

    @GetMapping("/materials/woods")
    public List<WoodType> getWoodTypes() {
        return converterService.getWoodTypes();
    }

    @GetMapping("/convert")
    public ConversionResult convert(
            @RequestParam String material,
            @RequestParam int quantity,
            @RequestParam(defaultValue = "false") boolean dyeWool) {

        return converterService.convert(material, quantity, dyeWool);
    }

    /** dyeWool=true counts coloured wool as white wool + dye, for players who dye their own. */
    @PostMapping("/convert/batch")
    public BatchResult convertBatch(@RequestBody Map<String, Integer> quantities,
                                    @RequestParam(defaultValue = "false") boolean dyeWool) {
        return converterService.convertBatch(quantities, dyeWool);
    }
}