/* SPDX-License-Identifier: CC0-1.0
 * RetroLAN GBA Controller Test. Original ROM, no commercial logo or BIOS code.
 * Expect ROM origin 0x08000000. The generator writes a header checksum.
 */
.syntax unified
.cpu arm7tdmi
.arm
.section .text, "ax", %progbits
.global _start
_start:
    b reset
    .space 156, 0                   /* Deliberately omit the Nintendo logo. */
    .ascii "PAD CHECK   "           /* Title, 12 bytes. */
    .ascii "RLNP01"                 /* Game/maker codes (private test). */
    .byte 0x96, 0, 0
    .space 7, 0
    .byte 0, 0, 0, 0
    .org 192
reset:
    ldr r8, =0x04000000             /* I/O. */
    ldr r9, =0x05000000             /* 256-color BG palette. */
    ldr r10, =0x0e000000            /* Battery SRAM. */
    ldr r11, =0x04000130            /* Key input. */
    mov r0, #0x80
    strh r0, [r8]                   /* Force blank while setting VRAM. */
    adr r0, palette
    mov r1, r9
    add r2, r0, #96
palette_copy:
    ldr r3, [r0], #4
    str r3, [r1], #4
    cmp r0, r2
    blo palette_copy

    adr r0, picture
    ldr r1, =0x06000000
    ldr r2, =0x06009600             /* 240 x 160 bytes of mode 4. */
picture_copy:
    ldr r3, [r0], #4
    str r3, [r1], #4
    cmp r1, r2
    blo picture_copy
    ldr r0, =0x0404                 /* Mode 4 + BG2. */
    strh r0, [r8]
    mov r0, #0x100
    strh r0, [r8, #0x20]
    strh r0, [r8, #0x26]

    ldr r0, =0x80
    strh r0, [r8, #0x84]           /* Enable sound hardware. */
    ldr r0, =0x1177
    strh r0, [r8, #0x80]           /* Route PSG square left and right. */
    ldr r0, =0x0002
    strh r0, [r8, #0x82]           /* PSG 100%. */
    ldr r4, =0x1d8c                 /* Idle RGB555. */
    ldr r5, =0x5630                 /* Active RGB555. */
    ldr r6, =0x2a07                 /* Pressed label color. */
    ldr r7, =0xffff                 /* Previous key state sentinel. */
wait_visible:
    ldrh r0, [r8, #6]
    cmp r0, #160
    bhs wait_visible
wait_blank:
    ldrh r0, [r8, #6]
    cmp r0, #160
    blo wait_blank
    ldrh r0, [r11]
    mvn r0, r0
    ldr r1, =1023
    and r0, r0, r1
    cmp r0, r7
    beq wait_visible
    /* Store a compact two-byte key mask in SRAM for the save/reload smoke. */
    strb r0, [r10]
    mov r1, r0, lsr #8
    strb r1, [r10, #1]
    mov r7, r0

    /* All button faces are independent palette entries, no frame redrawing. */
    add r1, r9, #16
    add r2, r9, #48
    mov r3, #10
change_button:
    tst r0, #1
    strhne r5, [r1], #2
    strheq r4, [r1], #2
    strhne r6, [r2], #2
    ldr r12, =0x7fff
    strheq r12, [r2], #2
    mov r0, r0, lsr #1
    subs r3, r3, #1
    bne change_button

    /* Quiet square tone while pressed, with a second pitch for shoulder buttons. */
    cmp r7, #0
    moveq r0, #0
    ldrne r0, =0x3080
    strh r0, [r8, #0x62]
    tst r7, #0x300
    ldreq r0, =0x8590
    ldrne r0, =0x8640
    strh r0, [r8, #0x64]
    b wait_visible
    .ltorg
    .balign 4
palette:
    .hword 0x0c42, 0x7fff, 0x5eeb, 0x183c, 0x1948, 0x254a, 0x25ef, 0x7d98
    .rept 10
    .hword 0x1d8c
    .endr
    .space 12
    .rept 10
    .hword 0x7fff
    .endr
    .space 28
picture:
    .incbin "gba-picture.raw"
    .balign 4
    .asciz "SRAM_V113"
