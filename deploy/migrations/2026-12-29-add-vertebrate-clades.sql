-- One-off: add the five clades the vertebrates domain places its birds and reptiles by (2026-12-29).
-- Runbook: docs/runbooks/local-stack.md, "Adding the vertebrate clades (one-off)".
--
-- It inserts vertebrata, reptilia, dinosauria, aves and serpentes into the table clade, as
-- domains/clades/clades-repository-test/src/main/resources/clades/clades.json holds them. Each is a bookmark on one EOL
-- node, so it has no lower boundary and no reference. No table, column or index changes.
--
-- It refuses (RAISE EXCEPTION, nothing changed) when a clade already has one of the five names or bookmarks one of the
-- five EOL nodes. It is one DO block, so it either adds all five or changes nothing. It is not applied automatically;
-- run it by hand against a database db-init built before these clades. Tested by AddVertebrateCladesMigrationIT.

DO $vertebrate_clades$
DECLARE
    existing TEXT;
BEGIN
    SELECT string_agg(name, ', ' ORDER BY name) INTO existing
    FROM clade
    WHERE name IN ('vertebrata', 'reptilia', 'dinosauria', 'aves', 'serpentes')
       OR (placement_kind = 'ON_EOL' AND eol_node IN ('2774383', '1703', '3014672', '695', '46559499'));
    IF existing IS NOT NULL THEN
        RAISE EXCEPTION 'Refusing to add the vertebrate clades: % already exist(s). Nothing was changed.', existing;
    END IF;

    INSERT INTO clade (name, display_name, placement_kind, eol_node, description_preschool,
                       description_elementary, description_secondary, description_university)
    VALUES
           ('vertebrata', 'Vertebrata', 'ON_EOL', '2774383',
            'Some animals have bones inside them, with a long bendy backbone down the middle. Fish, frogs, snakes, birds, dogs and you all have one. Run a finger down your back and you can feel yours.',
            'Vertebrata is the part of the animal tree whose members have a backbone: a row of small bones, called vertebrae, that protects the spinal cord. Fish, frogs, turtles, snakes, birds and mammals are all vertebrates, and so are people. They have a skeleton inside the body that grows with them, while an insect or a spider wears its skeleton on the outside and has to shed it to grow.',
            'Vertebrata is a group of chordates with a skull and a vertebral column around the spinal cord. Other shared features include a brain divided into regions, a closed circulation driven by a chambered heart, and an internal skeleton of cartilage or bone. Most living vertebrates also have jaws; the lampreys and hagfish are the jawless exceptions. Four-limbed vertebrates, the tetrapods, came from lobe-finned fish, so a bird, a lizard and a person all share a fish ancestor.',
            'Vertebrata within Chordata, sister to the tunicates in most molecular phylogenies. Characteristic innovations include neural crest and the ectodermal placodes, which build much of the head, its sense organs and its skeleton. Hagfish and lampreys form the clade Cyclostomata in molecular analyses, sister to the jawed vertebrates (Gnathostomata). Bony fishes (Osteichthyes) hold the tetrapods within their lobe-finned branch, so "fish" names a grade and not a clade.'),
           ('reptilia', 'Reptilia', 'ON_EOL', '1703',
            'Snakes, lizards, turtles and crocodiles are reptiles. Birds belong to the same family too! Look at a bird''s feet and you will see scales, just like a lizard''s.',
            'Reptilia is the part of the vertebrate tree that holds the turtles, the lizards and snakes, the crocodiles, and the birds. Most reptiles have dry skin covered in scales, breathe air all their lives, and lay eggs with a shell or a tough skin. Snakes, lizards and turtles warm up by basking in the sun. Birds are reptiles as well: they came from dinosaurs, and they still have scales on their legs and feet.',
            'Reptilia, read as a clade, is every descendant of the last common ancestor of turtles, lizards, snakes, crocodilians and birds. Older classifications kept birds in a class of their own, which left "reptiles" as a group with some of its members taken out. Crocodilians are more closely related to birds than to lizards. Reptiles are amniotes: the embryo grows inside membranes that keep it wet, so eggs can be laid on land. Scales made with beta-keratins cover the skin, and feathers are made of related proteins.',
            'Reptilia (often called Sauropsida) is the sister lineage of Synapsida, the branch that holds the mammals, within Amniota. Living reptiles fall into Lepidosauria (tuatara and squamates), Testudines and Archosauria (crocodilians and birds). Molecular data place the turtles beside the archosaurs, although their skull has no temporal openings, the condition once called anapsid. Ectothermy is ancestral and widespread in the group; the endothermy of birds arose on their own line, separately from that of mammals.'),
           ('dinosauria', 'Dinosauria', 'ON_EOL', '3014672',
            'Dinosaurs lived long, long ago. Some were as big as a house and some were as small as a chicken. One kind of dinosaur is still here: birds! When a robin hops across the grass, you are watching a little dinosaur.',
            'Dinosauria is the group of reptiles that holds Tyrannosaurus, Triceratops, the huge long-necked plant eaters, and every bird alive today. Dinosaurs walked with their legs straight under the body, not sprawled out to the sides like a lizard''s. Most died out 66 million years ago, around the time a huge asteroid hit the Earth. One group of small feathered dinosaurs lived on, and we call them birds.',
            'Dinosauria is a clade of archosaur reptiles that appeared in the Triassic, more than 230 million years ago. An upright stance, with the thigh bone fitting into an open hip socket, separates dinosaurs from most other reptiles. Birds descend from theropods, the group of two-legged dinosaurs that also holds Velociraptor. The evidence includes the wishbone, hollow bones, three-toed feet, and many fossils with feathers. The end-Cretaceous extinction, 66 million years ago, removed every dinosaur except the birds.',
            'Dinosauria is defined as the least inclusive clade containing Triceratops and the living birds, with some definitions adding a sauropodomorph so that all three classic branches stay inside. Its members share a largely or fully perforate acetabulum. The usual division sets Ornithischia against Saurischia (Sauropodomorpha and Theropoda), and a competing hypothesis groups theropods with ornithischians as Ornithoscelida. Birds nest deep in Theropoda, within Maniraptora, so "non-avian dinosaur" is the exact term for the extinct members.'),
           ('aves', 'Aves', 'ON_EOL', '695',
            'Birds have feathers, a beak and two wings. Baby birds hatch from eggs. Most birds can fly, but not all of them: penguins swim and ostriches run!',
            'Aves is the part of the tree of life that holds the birds. Every bird has feathers, and no other living animal does. Birds have a beak with no teeth, two legs, two wings, and light bones. They lay eggs with hard shells, and most parents keep the eggs warm and feed or guard the chicks. Birds make their own body heat, as people do. They are living dinosaurs, which makes them part of the reptile branch.',
            'Aves holds about eleven thousand living species. Feathers, toothless beaks, a wishbone, a high metabolic rate and a four-chambered heart are shared by all of them. Air flows one way through a bird''s lungs, helped by air sacs that reach into some of the bones. Chicks hatch along a range from helpless and naked, like a robin''s, to feathered with down and running within hours, like a killdeer''s. More than half of all bird species belong to one order, the perching birds (Passeriformes).',
            'Aves, here the living birds and their closest fossil relatives, is the only surviving lineage of theropod dinosaurs. The crown group splits into Palaeognathae (ratites and tinamous) and Neognathae, and the latter into Galloanserae (landfowl and waterfowl) and Neoaves. Neoaves diversified rapidly near the Cretaceous-Paleogene boundary, and the relationships among its deepest branches remain hard to resolve even with whole genomes. Ordinal limits still move: the New World vultures, for example, are placed in Accipitriformes by some lists and in Cathartiformes by others.'),
           ('serpentes', 'Serpentes', 'ON_EOL', '46559499',
            'Snakes are long animals with no legs. They slide along on their tummies and smell the air with their tongues. If you see a snake, stay back and look with your eyes, not your hands.',
            'Serpentes is the group of reptiles that holds all the snakes. A snake has no legs, no eyelids that blink and no ear openings. It flicks its tongue to pick up smells. Every snake eats other animals and swallows them whole. Some snakes have venom, which they use to catch food, and most do not hurt people. You cannot always tell which kind you are looking at, so watch from a distance and never pick one up.',
            'Serpentes is a group of squamate reptiles with about four thousand living species. Snakes came from four-legged lizards, and a few, such as pythons and boas, still have tiny remains of hind legs. The two halves of the lower jaw are joined by stretchy tissue, so a snake can swallow prey wider than its head. Pit vipers, such as rattlesnakes, have a heat-sensing pit between the eye and the nostril. Because snakes sit inside the lizard branch of the tree, "lizard" is the name for every squamate that is not a snake.',
            'Serpentes nests within Squamata, and molecular phylogenies group it with Iguania and Anguimorpha as Toxicofera. That grouping has been used to argue for a single early origin of oral toxins, which is debated. Living snakes divide into the burrowing blind snakes and Alethinophidia, whose largest branch, Caenophidia, holds the vipers, elapids and colubrids. Fossils with hind limbs, such as Najash, show that limb loss was gradual. "Lizards" are therefore paraphyletic without the snakes, which is why this tree has a clade for snakes and none for lizards.');

    RAISE NOTICE 'added 5 vertebrate clades';
END
$vertebrate_clades$;
