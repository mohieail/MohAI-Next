# MohAI Character Preview Package

Status: review-only; not integrated into the Android app.

## Character identity
- Character ID: `mohai-original`
- Visual source: the owner-approved four-view reference image supplied in the conversation.
- Front and rear torso displays are separate mandatory parts.
- Circular chest core light remains a separate element.

## Skeleton and animation ownership
Each character is delivered as its own character package with its own:
- armature/skeleton and joint hierarchy;
- mesh skinning and weights;
- animation clips authored for that character;
- materials, identity screens, and accessories.

For this MohAI preview, the required clip names are Idle, Wave, Walk, Dance, Talk, Jump, and Climb. Presence of a clip or bone name alone is not acceptance: joint deformation and motion must be visually reviewed.

## Review gate
The GLB and four renders are preview artifacts only. They must not be copied into Android assets or wired into the app until the owner explicitly approves the appearance and animation quality.
