# MohAI Official Character Reference — Locked Specification

Status: USER-APPROVED VISUAL REFERENCE  
Scope: MohAI humanoid 3D character, rig, animations, materials, and Android presentation.

## Source of truth
Use the four-view character reference image supplied by the project owner in the conversation on 2027-01-02. It shows front, three-quarter, side, and rear views. Do not substitute the previous floating-bubble concept or invent a redesign.

The original uploaded image must be retained as the canonical visual asset in the repository when its binary file is added. This document records the approval and non-negotiable requirements; it is not a substitute for the image asset itself.

## Non-negotiable visual requirements
- Reproduce the same white/silver friendly humanoid robot, proportions, silhouette, armor panels, dark mechanical joints, turquoise lighting, head, face, side audio modules, antenna, hands, fingers, legs, knees, ankles, and boots.
- Preserve the front face display exactly in design, shape, placement, and proportions.
- Preserve the front torso display exactly as shown, including its position below the circular chest core light and its visible "Moh Ai" identity.
- **Preserve the rear/back display too**: it is a required, separate visible display on the back torso, with the design, position, proportions, and turquoise details shown in the rear view. It must not be omitted, moved to the front, merged with the front display, or redesigned.
- Keep the circular chest core light as a separate element; do not replace it with either torso display.
- Do not change screen designs, screen proportions, text treatment, or placement without explicit owner approval.

## Structural and rigging requirements
Build one complete humanoid character with a connected skeleton and articulated joints. Include appropriate bones and skinning for the spine, neck, head, shoulders, upper arms, elbows/forearms, wrists, hands/fingers, pelvis, upper/lower legs, knees, ankles, and feet/toes. Bone-name presence alone is not acceptance: verify joint hierarchy, skin weights, mesh-to-bone binding, deformation, and animation behavior.

## Acceptance gates
1. Compare front, side, three-quarter, and rear renders against the supplied reference before rig approval.
2. Verify both front and rear torso displays exist, are correctly placed, readable, and visible in rendered views and exported GLB.
3. Test representative joint deformations and each required animation; reject mesh intersections, detached parts, broken joints, and implausible deformation.
4. Validate the exported GLB and render it inside the Android app/emulator. CI success alone does not establish visual fidelity or real-device success.
5. Report unverified items and blockers explicitly. Never claim a visual or device test passed unless it was actually performed.

## Change control
Any visual deviation from the supplied reference, especially either torso display, requires explicit approval from the project owner. This specification does not authorize changing signing files, secrets, the main branch, or unrelated app features.
